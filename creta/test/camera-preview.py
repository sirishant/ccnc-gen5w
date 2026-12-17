"""Make a local HTML gallery from upstream Art output. No stock artwork needed."""
from pathlib import Path
import base64
import sys

art = Path(__file__).resolve().parents[2] / "ccnc-rearcam/build/art/rearcam/res"

def image(name, night):
    path = art / ("drawable-night-nodpi" if night else "drawable-nodpi") / (name + ".png")
    return '<img alt="' + name + '" src="data:image/png;base64,' + base64.b64encode(path.read_bytes()).decode() + '">'

html = """<!doctype html><html lang="en"><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1">
<title>ccNC 2.1.0 · Camera controls</title>
<style>
body{font:16px/1.55 system-ui,sans-serif;color:#142a40;background:#e6edf2;margin:5% auto;padding:0 20px;max-width:950px}
header{letter-spacing:2px;color:#275d7c;font-weight:650}h1{font-size:clamp(28px,5vw,46px);margin:8px 0}h2{margin:0;font-weight:550}section{padding:24px;background:#fff;margin:20px 0;border-radius:18px}
.night{color:white;background:#111b27}article{display:flex;flex-wrap:wrap;gap:20px;align-items:center;margin:22px 0}
button{border:0;padding:0;background:none;display:grid;cursor:pointer;place-items:center}img{grid-area:1/1;max-width:100%}button .press,button:is(:active,:focus-visible) .normal{display:none}button:is(:active,:focus-visible) .press{display:block}
small{opacity:.83}hr{border:0;border-top:1px solid #7893ac55}
</style>
<header>GEN5W &nbsp; / &nbsp; ccNC 2.1.0</header><h1>Reverse camera controls</h1>
<p>These are the upstream control images at their original sizes. Press and hold a button to see its active state. The layout is illustrative. The video feed and guidelines are omitted.</p>"""
for night in (False, True):
    html += '<section class="%s"><h2>%s</h2><article>' % (("night","Night") if night else ("day","Day"))
    for button, a, b in [('back','n','p'),('zoom_out','nor','push'),('zoom_in','nor','push'),('minus','nor','push'),('plus','nor','push')]:
        html += '<button aria-label="'+button+'">'
        for state, suffix in [('normal',a),('press',b)]:
            for layer in (['_','_ic_'] if button in ('plus','minus') else ['_']):
                html += image('cam_btn_'+button+layer+suffix,night).replace('<img ', '<img class="'+state+'" ')
        html += '</button>'
    html += '</article>'+image('cam_etc_bar_5_bg',night)+'</section>'
html += """<section><h2>Creta Electric · 260902</h2><p>The stock APK matched only the wide back button group. The two images below are the normal and pressed states. Seven other groups failed upstream checks for resource names, size or layout.</p><article>"""
html += image('cam_btn_back_drvm_n',False)+image('cam_btn_back_drvm_p',False)
html += '</article><hr><small>Offline compatibility preview only. The HMG-API package leaves the stock camera application intact.</small></section></html>'
Path(sys.argv[1]).write_text(html)
