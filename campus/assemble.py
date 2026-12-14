from pathlib import Path as P
import base64,hashlib
get=lambda f:P(f).read_text()
def build(native):
    js='const nativeApp='+str(native).lower()+';\n'+get('calendar.js')+'\n'+get('trial.js')
    sha=base64.b64encode(hashlib.sha256(js.encode()).digest()).decode()
    return f"""<!doctype html><html lang="zh-CN"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover"><meta name="referrer" content="no-referrer"><meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'sha256-{sha}'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'; connect-src 'none'"><title>晚安小记 · 校园体验</title><style>{get("style.css")}</style></head><body><template id="pet">{get('pet.svg')}</template><main id="app"></main><script>{js}</script></body></html>"""
P("assets").mkdir(exist_ok=True)
P("assets/index.html").write_text(build(True))
P("campus.html").write_text(build(False))
