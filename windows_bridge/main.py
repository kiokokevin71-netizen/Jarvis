from __future__ import annotations
import logging, os, threading, time, secrets
from typing import Optional
import MetaTrader5 as mt5
from dotenv import load_dotenv
from fastapi import FastAPI, Header, HTTPException, Depends, Query
from pydantic import BaseModel, Field

load_dotenv()
logging.basicConfig(level=os.getenv("LOG_LEVEL", "INFO"))
log = logging.getLogger("jarvis.bridge")
TOKEN = os.getenv("JARVIS_API_TOKEN", "").strip()
MAGIC = int(os.getenv("JARVIS_MAGIC", "7121401"))
MAX_POSITIONS = int(os.getenv("MAX_BASKET_POSITIONS", "10"))
MAX_LOT = float(os.getenv("MAX_LOT_PER_POSITION", "0.10"))
MAX_SLIPPAGE = int(os.getenv("MAX_SLIPPAGE_POINTS", "100"))
# Existing Android builds verify the DEMO account before sending basket requests.
# Auto-arm only that freshly verified DEMO session; process startup remains DISARMED.
AUTO_ARM_DEMO_AFTER_VERIFY = os.getenv("AUTO_ARM_DEMO_AFTER_VERIFY", "true").strip().lower() in ("1", "true", "yes", "on")
MT5_PATH = os.getenv("MT5_PATH", "").strip()
lock = threading.RLock()
verified = None
armed = False
armed_identity = None
app = FastAPI(title="Jarvis MT5 Bridge", version="1.0.0")

def auth(authorization: str = Header(default="")):
    if not TOKEN or TOKEN == "GENERATED_BY_INSTALLER":
        raise HTTPException(503, "Bridge token is not configured.")
    supplied = authorization[7:] if authorization.startswith("Bearer ") else ""
    if not secrets.compare_digest(supplied, TOKEN):
        raise HTTPException(401, "Invalid bearer token.")

def identity(info):
    return (int(info.login), str(info.server), str(info.company))

def disarm():
    global armed, armed_identity
    armed, armed_identity = False, None

def initialize_terminal():
    """Attach this bridge process to the installed desktop terminal and keep its IPC session alive."""
    terminal = mt5.terminal_info()
    if terminal is not None and terminal.connected:
        return terminal
    if terminal is not None:
        try:
            mt5.shutdown()
        except Exception:
            pass
    kwargs = {"timeout": 15000}
    if MT5_PATH:
        kwargs["path"] = MT5_PATH
    if not mt5.initialize(**kwargs):
        raise RuntimeError("MT5 initialize failed in bridge process: " + str(mt5.last_error()))
    terminal = mt5.terminal_info()
    if terminal is None or not terminal.connected:
        raise RuntimeError("MT5 terminal did not establish a connected IPC session: " + str(mt5.last_error()))
    log.info("MT5 IPC connected: path=%s data_path=%s", terminal.path, terminal.data_path)
    return terminal

def ready():
    try:
        terminal = initialize_terminal()
        info = mt5.account_info()
    except Exception as exc:
        raise HTTPException(503, "MT5 terminal/account unavailable in bridge process: " + str(exc))
    if terminal is None or info is None:
        raise HTTPException(503, "MT5 terminal/account unavailable in bridge process: " + str(mt5.last_error()))
    if not terminal.connected:
        raise HTTPException(503, "MT5 terminal is disconnected.")
    return info

def verified_account():
    info = ready()
    if verified is None or identity(info) != verified["identity"]:
        disarm()
        raise HTTPException(409, "Account is not verified for this session.")
    return info

def armed_account():
    info = verified_account()
    terminal = mt5.terminal_info()
    if not armed or armed_identity != identity(info):
        raise HTTPException(423, "Execution is DISARMED. Explicit DEMO authorization required.")
    if info.trade_mode != mt5.ACCOUNT_TRADE_MODE_DEMO:
        disarm()
        raise HTTPException(403, "Only DEMO execution is enabled.")
    if terminal is None or not terminal.connected or not terminal.trade_allowed or not info.trade_allowed:
        disarm()
        raise HTTPException(403, "MT5 terminal disconnected or trading permission revoked; bridge auto-disarmed.")
    return info

def get_symbol(name: str):
    s = mt5.symbol_info(name)
    if s is None:
        raise HTTPException(404, "Unknown symbol: " + name)
    if not s.visible and not mt5.symbol_select(name, True):
        raise HTTPException(409, "Could not select symbol: " + name)
    return s

def resolve(preferred: str, required=True):
    candidates = [preferred]
    if preferred.upper() == "XAUUSD":
        candidates += ["GOLD", "XAUUSDm", "XAUUSD."]
    for name in candidates:
        if mt5.symbol_info(name):
            mt5.symbol_select(name, True)
            return name
    if required:
        raise HTTPException(404, "Could not resolve symbol " + preferred)
    return None

def spec(name: str):
    s = get_symbol(name)
    return {"resolved_symbol": name, "digits": int(s.digits), "point": float(s.point),
            "contract_size": float(s.trade_contract_size), "tick_value": float(s.trade_tick_value),
            "tick_size": float(s.trade_tick_size), "volume_min": float(s.volume_min),
            "volume_step": float(s.volume_step), "volume_max": float(s.volume_max),
            "trade_allowed": bool(s.trade_mode != mt5.SYMBOL_TRADE_MODE_DISABLED),
            "stop_level_points": int(s.trade_stops_level), "freeze_level_points": int(s.trade_freeze_level),
            "execution_mode": "MARKET"}

class VerifyRequest(BaseModel):
    login: str
    password: str
    server: str
    broker: str
    expected_environment: str

class ProfitRequest(BaseModel):
    direction: str
    symbol: str
    volume: float = Field(gt=0)
    open_price: float = Field(gt=0)
    close_price: float = Field(gt=0)

class BasketRequest(BaseModel):
    basket_id: str
    symbol: str
    direction: str
    position_count: int = Field(ge=1, le=MAX_POSITIONS)
    lot_per_position: float = Field(gt=0, le=MAX_LOT)
    max_slippage_points: int = Field(ge=0, le=MAX_SLIPPAGE)

class CloseRequest(BaseModel):
    basket_id: Optional[str] = None
    max_slippage_points: int = Field(ge=0, le=MAX_SLIPPAGE)

@app.on_event("startup")
def startup():
    try:
        initialize_terminal()
    except Exception:
        log.exception("MT5 startup attach failed; bridge will retry on the next API request.")

@app.get("/health")
def health():
    terminal, info = mt5.terminal_info(), mt5.account_info()
    return {"status": "ok", "service": "jarvis-mt5-bridge", "port": 8000,
            "mt5_initialized": bool(terminal), "mt5_connected": bool(info and terminal and terminal.connected),
            "execution_armed": bool(armed), "mode": "DEMO_ONLY", "timestamp_ms": int(time.time()*1000)}

@app.post("/api/v1/account/verify", dependencies=[Depends(auth)])
def verify(req: VerifyRequest):
    global verified, armed, armed_identity
    with lock:
        disarm()
        verified = None
        if req.expected_environment.upper() != "DEMO":
            raise HTTPException(403, "This bridge accepts DEMO accounts only.")
        try:
            mt5.shutdown()
        except Exception:
            pass
        kwargs = {"timeout": 15000, "login": int(req.login), "password": req.password, "server": req.server}
        if MT5_PATH:
            kwargs["path"] = MT5_PATH
        if not mt5.initialize(**kwargs):
            raise HTTPException(503, "MT5 login failed: " + str(mt5.last_error()))
        info, terminal = mt5.account_info(), mt5.terminal_info()
        if info is None or terminal is None:
            raise HTTPException(503, "MT5 account unavailable.")
        if info.trade_mode != mt5.ACCOUNT_TRADE_MODE_DEMO:
            raise HTTPException(403, "Connected account is not DEMO.")
        if int(info.login) != int(req.login) or str(info.server).lower() != req.server.lower():
            raise HTTPException(403, "Login/server identity mismatch.")
        if req.broker and req.broker.lower() not in str(info.company).lower():
            raise HTTPException(403, "Broker/company identity mismatch.")
        verified = {"identity": identity(info), "verified_at": int(time.time())}
        # Compatibility mode for the already-installed Android client: a successful fresh
        # DEMO verification authorizes automatic basket requests without an app rebuild.
        # Never arm if MT5 is disconnected or trading permissions are unavailable.
        if AUTO_ARM_DEMO_AFTER_VERIFY and terminal.connected and terminal.trade_allowed and info.trade_allowed:
            armed, armed_identity = True, identity(info)
        else:
            disarm()
        gold = resolve("XAUUSD", required=False)
        return {"login": str(info.login), "broker": str(info.company), "server": str(info.server),
                "is_real_account": False, "currency": str(info.currency), "balance": float(info.balance),
                "equity": float(info.equity), "margin": float(info.margin), "free_margin": float(info.margin_free),
                "margin_level_pct": float(info.margin_level or 0), "leverage": int(info.leverage),
                "margin_mode": "HEDGING" if info.margin_mode == mt5.ACCOUNT_MARGIN_MODE_RETAIL_HEDGING else "NETTING",
                "trade_allowed": bool(info.trade_allowed and terminal.trade_allowed),
                "terminal_available": True, "terminal_connected": bool(terminal.connected),
                "resolved_gold_symbol": gold, "symbol_spec": spec(gold) if gold else None}

@app.get("/api/v1/bridge/status", dependencies=[Depends(auth)])
def bridge_status():
    try:
        initialize_terminal()
    except Exception:
        log.exception("Bridge status could not attach to MT5.")
    terminal, info = mt5.terminal_info(), mt5.account_info()
    return {"status": "ok", "service": "jarvis-mt5-bridge", "port": 8000,
            "mt5_initialized": bool(terminal),
            "mt5_connected": bool(info and terminal and terminal.connected),
            "execution_armed": bool(armed), "mode": "DEMO_ONLY",
            "timestamp_ms": int(time.time() * 1000)}

@app.get("/api/v1/account/status", dependencies=[Depends(auth)])
def account_status():
    info = verified_account()
    terminal = mt5.terminal_info()
    gold = resolve("XAUUSD", required=False)
    return {"login": str(info.login), "broker": str(info.company), "server": str(info.server),
            "is_real_account": False, "currency": str(info.currency), "balance": float(info.balance),
            "equity": float(info.equity), "margin": float(info.margin), "free_margin": float(info.margin_free),
            "margin_level_pct": float(info.margin_level or 0), "leverage": int(info.leverage),
            "margin_mode": "HEDGING" if info.margin_mode == mt5.ACCOUNT_MARGIN_MODE_RETAIL_HEDGING else "NETTING",
            "trade_allowed": bool(info.trade_allowed and terminal and terminal.trade_allowed),
            "terminal_available": terminal is not None,
            "terminal_connected": bool(terminal and terminal.connected),
            "resolved_gold_symbol": gold, "symbol_spec": spec(gold) if gold else None}

@app.get("/api/v1/symbol/resolve", dependencies=[Depends(auth)])
def symbol_resolve(preferred: str = "XAUUSD"):
    verified_account()
    return spec(resolve(preferred))

@app.get("/api/v1/market/tick", dependencies=[Depends(auth)])
def tick(symbol: str):
    verified_account()
    s, t = get_symbol(symbol), mt5.symbol_info_tick(symbol)
    if t is None:
        raise HTTPException(503, "No current tick for " + symbol)
    rates = mt5.copy_rates_from_pos(symbol, mt5.TIMEFRAME_D1, 0, 1)
    day_open = float(rates[-1]["open"]) if rates is not None and len(rates) else float(t.bid)
    change = float(t.bid) - day_open
    return {"symbol": symbol, "bid": float(t.bid), "ask": float(t.ask),
            "spread_points": int(round((t.ask-t.bid)/s.point)), "daily_change": change,
            "daily_change_pct": (change/day_open*100 if day_open else 0),
            "timestamp_ms": int(t.time_msc)}

TF_SECONDS = {"M1":60,"M2":120,"M3":180,"M4":240,"M5":300,"M6":360,"M10":600,
              "M12":720,"M15":900,"M20":1200,"M30":1800,"H1":3600,"H2":7200,
              "H3":10800,"H4":14400,"H6":21600,"H8":28800,"H12":43200,
              "D1":86400,"W1":604800,"MN1":2592000}

@app.get("/api/v1/market/candles", dependencies=[Depends(auth)])
def candles(symbol: str, timeframe: str = "M1", count: int = Query(120, ge=2, le=2000)):
    verified_account()
    get_symbol(symbol)
    tf_name = timeframe.upper()
    tf = getattr(mt5, "TIMEFRAME_" + tf_name, None)
    if tf is None or tf_name not in TF_SECONDS:
        raise HTTPException(400, "Unsupported timeframe.")
    rates = mt5.copy_rates_from_pos(symbol, tf, 0, count)
    if rates is None:
        raise HTTPException(503, "Candle retrieval failed: " + str(mt5.last_error()))
    now = int(time.time())
    return [{"open_time_sec":int(r["time"]), "open":float(r["open"]), "high":float(r["high"]),
             "low":float(r["low"]), "close":float(r["close"]), "volume":int(r["tick_volume"]),
             "is_closed":int(r["time"]) < now-TF_SECONDS[tf_name]} for r in rates]

def pos_dto(p):
    comment = str(p.comment or "")
    parts = comment.split(":")
    basket_id = parts[1] if len(parts) >= 3 and parts[0] == "J" else comment
    return {"ticket":int(p.ticket), "basket_id":basket_id, "symbol":str(p.symbol),
            "direction":"BUY" if p.type == mt5.POSITION_TYPE_BUY else "SELL",
            "lot_size":float(p.volume), "open_price":float(p.price_open),
            "current_price":float(p.price_current), "floating_profit":float(p.profit),
            "swap":float(p.swap), "commission":0.0, "fee":0.0, "open_time_ms":int(p.time_msc)}

@app.get("/api/v1/positions", dependencies=[Depends(auth)])
def positions(symbol: Optional[str] = None):
    verified_account()
    rows = mt5.positions_get(symbol=symbol) if symbol else mt5.positions_get()
    if rows is None:
        raise HTTPException(503, "Position query failed: " + str(mt5.last_error()))
    return [pos_dto(p) for p in rows if int(p.magic) == MAGIC]

@app.get("/api/v1/orders", dependencies=[Depends(auth)])
def orders(symbol: Optional[str] = None):
    verified_account()
    rows = mt5.orders_get(symbol=symbol) if symbol else mt5.orders_get()
    if rows is None:
        raise HTTPException(503, "Order query failed: " + str(mt5.last_error()))
    return [{"ticket":int(o.ticket), "symbol":str(o.symbol), "volume":float(o.volume_current),
             "price":float(o.price_open)} for o in rows if int(o.magic) == MAGIC]

@app.post("/api/v1/calc_profit", dependencies=[Depends(auth)])
def calc_profit(req: ProfitRequest):
    verified_account()
    get_symbol(req.symbol)
    direction = req.direction.upper()
    order_type = mt5.ORDER_TYPE_BUY if direction == "BUY" else mt5.ORDER_TYPE_SELL if direction == "SELL" else None
    if order_type is None:
        raise HTTPException(400, "direction must be BUY or SELL")
    value = mt5.order_calc_profit(order_type, req.symbol, req.volume, req.open_price, req.close_price)
    if value is None:
        raise HTTPException(422, "Profit calculation failed: " + str(mt5.last_error()))
    return {"profit":float(value)}

@app.post("/api/v1/execution/arm", dependencies=[Depends(auth)])
def arm(payload: dict):
    global armed, armed_identity
    with lock:
        info = verified_account()
        if payload.get("environment") != "DEMO" or int(payload.get("login",-1)) != int(info.login) or payload.get("server") != info.server:
            raise HTTPException(403, "Authorization identity/environment mismatch.")
        terminal = mt5.terminal_info()
        if info.trade_mode != mt5.ACCOUNT_TRADE_MODE_DEMO or not info.trade_allowed or terminal is None or not terminal.trade_allowed:
            raise HTTPException(403, "Account/terminal is not eligible for DEMO execution.")
        armed, armed_identity = True, identity(info)
        return {"armed":True,"environment":"DEMO","login":str(info.login),"server":str(info.server)}

@app.post("/api/v1/execution/disarm", dependencies=[Depends(auth)])
def disarm_route():
    with lock:
        disarm()
        return {"armed":False}

@app.get("/api/v1/execution/status", dependencies=[Depends(auth)])
def execution_status():
    info = verified_account()
    terminal = mt5.terminal_info()
    if terminal is None or not terminal.connected or not terminal.trade_allowed or not info.trade_allowed:
        disarm()
    return {"armed":bool(armed and armed_identity == identity(info)),
            "environment":"DEMO","login":str(info.login),"server":str(info.server)}

def filling_type(symbol_info):
    mode = int(symbol_info.filling_mode)
    if mode & int(getattr(mt5, "SYMBOL_FILLING_FOK", 1)):
        return mt5.ORDER_FILLING_FOK
    if mode & int(getattr(mt5, "SYMBOL_FILLING_IOC", 2)):
        return mt5.ORDER_FILLING_IOC
    return mt5.ORDER_FILLING_RETURN

def send_order(symbol, direction, volume, deviation, comment):
    s, t = get_symbol(symbol), mt5.symbol_info_tick(symbol)
    if t is None:
        raise RuntimeError("No live tick.")
    buy = direction == "BUY"
    req = {"action":mt5.TRADE_ACTION_DEAL,"symbol":symbol,"volume":float(volume),
           "type":mt5.ORDER_TYPE_BUY if buy else mt5.ORDER_TYPE_SELL,
           "price":float(t.ask if buy else t.bid),"deviation":int(deviation),"magic":MAGIC,
           "comment":comment[:31],"type_time":mt5.ORDER_TIME_GTC,"type_filling":filling_type(s)}
    result = mt5.order_send(req)
    if result is None or result.retcode not in (mt5.TRADE_RETCODE_DONE, mt5.TRADE_RETCODE_DONE_PARTIAL):
        raise RuntimeError("Order rejected: " + str(getattr(result,"comment",mt5.last_error())))
    return result

@app.post("/api/v1/basket/open", dependencies=[Depends(auth)])
def basket_open(req: BasketRequest):
    with lock:
        armed_account()
        direction = req.direction.upper()
        if direction not in ("BUY","SELL"):
            raise HTTPException(400, "direction must be BUY or SELL.")
        s = get_symbol(req.symbol)
        if s.trade_mode == mt5.SYMBOL_TRADE_MODE_DISABLED:
            raise HTTPException(403, "Symbol trading disabled.")
        if req.lot_per_position < s.volume_min or req.lot_per_position > min(s.volume_max,MAX_LOT):
            raise HTTPException(400, "Lot exceeds configured or broker limits.")
        n = round((req.lot_per_position-s.volume_min)/s.volume_step)
        if abs((s.volume_min+n*s.volume_step)-req.lot_per_position) > 1e-8:
            raise HTTPException(400, "Lot size violates broker volume step.")
        opened = []
        try:
            for i in range(req.position_count):
                r = send_order(req.symbol,direction,req.lot_per_position,req.max_slippage_points,
                               "J:"+req.basket_id[:12]+":"+str(i+1))
                opened.append(int(r.order))
            rows = mt5.positions_get(symbol=req.symbol) or []
            comments = {"J:"+req.basket_id[:12]+":"+str(i+1) for i in range(req.position_count)}
            return {"success":True,"positions":[pos_dto(p) for p in rows if p.comment in comments],
                    "error_message":None}
        except Exception as exc:
            for p in (mt5.positions_get(symbol=req.symbol) or []):
                if int(p.magic)==MAGIC and str(p.comment).startswith("J:"+req.basket_id[:12]+":"):
                    try: close_position(p,req.max_slippage_points)
                    except Exception: log.exception("Rollback close failed for ticket %s",p.ticket)
            raise HTTPException(502,"Basket failed; rollback attempted. Reconcile MT5 before retrying: "+str(exc))

def close_position(p,deviation):
    t, s = mt5.symbol_info_tick(p.symbol), get_symbol(p.symbol)
    if t is None: raise RuntimeError("No tick for "+p.symbol)
    buy = p.type == mt5.POSITION_TYPE_SELL
    req={"action":mt5.TRADE_ACTION_DEAL,"position":int(p.ticket),"symbol":p.symbol,
         "volume":float(p.volume),"type":mt5.ORDER_TYPE_BUY if buy else mt5.ORDER_TYPE_SELL,
         "price":float(t.ask if buy else t.bid),"deviation":int(deviation),"magic":MAGIC,
         "comment":"JARVIS_CLOSE","type_time":mt5.ORDER_TIME_GTC,"type_filling":filling_type(s)}
    result=mt5.order_send(req)
    if result is None or result.retcode not in (mt5.TRADE_RETCODE_DONE,mt5.TRADE_RETCODE_DONE_PARTIAL):
        raise RuntimeError("Close rejected for "+str(p.ticket)+": "+str(getattr(result,"comment",mt5.last_error())))
    return result

@app.post("/api/v1/basket/close_all", dependencies=[Depends(auth)])
def close_all(req: CloseRequest):
    with lock:
        verified_account()
        rows=mt5.positions_get()
        if rows is None:
            raise HTTPException(503, "Position query failed before close-all: " + str(mt5.last_error()))
        targets=[p for p in rows if int(p.magic)==MAGIC and
                 (req.basket_id is None or str(p.comment or "").startswith("J:"+req.basket_id[:12]+":"))]
        closed, pnl, swap, errors=[],0.0,0.0,[]
        for p in targets:
            try:
                result=close_position(p,req.max_slippage_points)
                closed.append(int(p.ticket))
                pnl += float(getattr(result,"profit",0.0) or 0.0)
                swap += float(p.swap)
            except Exception as exc: errors.append(str(exc))
        remaining=mt5.positions_get()
        if remaining is None:
            errors.append("Could not verify remaining positions: " + str(mt5.last_error()))
            remaining=[]
        count=sum(1 for p in remaining if int(p.magic)==MAGIC and
                  (req.basket_id is None or str(p.comment or "").startswith("J:"+req.basket_id[:12]+":")))
        return {"success":not errors and count==0,"closed_tickets":closed,"average_exit_price":0.0,
                "total_realized_pnl":pnl,"total_commission":0.0,"total_swap":swap,
                "remaining_open_count":count,"error_message":"; ".join(errors) or None}

@app.on_event("shutdown")
def shutdown():
    disarm()
    try: mt5.shutdown()
    except Exception: pass
