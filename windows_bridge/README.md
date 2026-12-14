# Jarvis Windows MT5 Bridge

Local Windows adapter for the Jarvis Android client and one MetaTrader 5 desktop terminal. The service listens on TCP port 8000, authenticates every API route except health, and is restricted to DEMO execution.

## Requirements
- Windows 10/11 x64
- 64-bit Python 3.12
- MetaTrader 5 desktop installed and logged into the intended DEMO account
- Tailscale connected on Windows and Android

## Install and run
1. Extract this directory to a stable location, e.g. C:\Jarvis\windows_bridge.
2. Open MT5 and log into the intended DEMO account.
3. Connect Tailscale on the Windows PC.
4. Open PowerShell in this directory and run (use an Administrator PowerShell once if you want the installer to create the restricted firewall rule automatically):

   \`\`\`powershell
   Set-ExecutionPolicy -Scope Process Bypass
   .\install.ps1
   .\start.ps1
   \`\`\`

5. start.ps1 reads the PC's own Tailscale MagicDNS name from `tailscale status --json` and prints the exact Android URL with `:8000`, health URL, MT5 executable path, and bearer token.
6. In Jarvis Settings, choose MT5 BRIDGE, enter the printed **Android URL** (the PC MagicDNS hostname plus `:8000`) and token in the DEMO profile, save, then tap Test Bridge and Verify.

The installer generates a cryptographically strong token once. Existing .env is preserved on later installs. The token is stored only in the local ignored .env file. Never commit, screenshot, or share it. Rotate it locally if exposed.

## Network security
- Use only over the private Tailscale network.
- Do not configure router port forwarding or expose TCP 8000 to the public internet.
- The installer creates a Windows Firewall inbound TCP 8000 rule restricted to Tailscale peer addresses (100.64.0.0/10) when run elevated. Otherwise create that restricted rule manually; do not open the port to Any remote address.
- HTTP is used within the private tailnet; this is not a public TLS service.

## Execution safety
- Bridge starts DISARMED on every process start.
- By default, a successful fresh verification of the intended DEMO account automatically arms that verified session for the existing Android client (`AUTO_ARM_DEMO_AFTER_VERIFY=true`). Set it to `false` to require the app's explicit ARM request.
- Auto-arm is refused if MT5 is disconnected or trading permissions are unavailable. LIVE/REAL verification is rejected.
- Re-verification resets authorization before validating the new session; shutdown clears authorization.
- Basket open is blocked until an explicit DEMO arm request.
- close_all is limited to positions with the configured Jarvis magic number.
- Multi-order basket opening is not atomic. A failed basket triggers best-effort rollback; reconcile the MT5 terminal before retrying.
- Do not raise lot limits or remove the disarm interlock to make a connection test pass.

## Android integration status
The current Android Mt5BridgeApi.kt has not yet declared calls for execution arm/disarm/status. Consequently, the current app cannot arm this bridge and basket-open will correctly return HTTP 423 until Android integration is implemented and tested. The bridge is not production-ready for unattended trading merely because the API starts.

## API
Except GET /health, all routes require Authorization: Bearer <token>.
- GET /api/v1/bridge/status
- GET /api/v1/account/status (read-only; does not re-authenticate or disarm)
- POST /api/v1/account/verify
- GET /api/v1/symbol/resolve?preferred=XAUUSD
- GET /api/v1/market/tick?symbol=XAUUSD
- GET /api/v1/market/candles?symbol=XAUUSD&timeframe=M1&count=120
- GET /api/v1/positions
- GET /api/v1/orders
- POST /api/v1/calc_profit
- POST /api/v1/execution/arm
- POST /api/v1/execution/disarm
- GET /api/v1/execution/status
- POST /api/v1/basket/open
- POST /api/v1/basket/close_all

Health: http://127.0.0.1:8000/health
