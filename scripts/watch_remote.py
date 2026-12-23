"""Shows the code of every remote button you press, so you can map it in theme/config.json ("app_keys").
Changes nothing on the TV. Run it with cleanyourtv's own Python, after its first connection to the TV:
  tools\\venv\\Scripts\\python.exe <this file> <cleanyourtv folder> <tv ip> [seconds]"""
import os, re, sys
from adb_shell.adb_device import AdbDeviceTcp
from adb_shell.auth.sign_pythonrsa import PythonRSASigner
if len(sys.argv) < 3: sys.exit(__doc__)
key = os.path.join(sys.argv[1], "tools", "adbkey", "adbkey"); n = int(sys.argv[3]) if len(sys.argv) > 3 else 30
dev = AdbDeviceTcp(sys.argv[2], 5555, default_transport_timeout_s=20)
dev.connect(rsa_keys=[PythonRSASigner(open(key + ".pub").read(), open(key).read())], auth_timeout_s=30)
print(f"Press one button at a time, for {n} seconds.", flush=True); buf = ""
# The ticks keep the connection alive while nothing is pressed.
for chunk in dev.streaming_shell(f"getevent -t & P=$!; for i in $(seq 1 {n}); do sleep 1; echo T; done; kill $P", read_timeout_s=20):
    buf += chunk; *lines, buf = buf.split("\n")
    for l in lines:
        m = re.search(r"/dev/input/event\d+: 0001 (\w{4}) 00000001", l)
        if m: print(f'button code {int(m[1], 16)}  ->  "scan:{int(m[1], 16)}:settings" or "scan:{int(m[1], 16)}:<app package>"', flush=True)
dev.close(); print("done")
