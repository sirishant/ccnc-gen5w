"""Write a self-contained gallery for Art's --su2iev-260902 output."""
from pathlib import Path
from base64 import b64encode
import sys

root = Path(sys.argv[1])
html = """<!doctype html><html lang="en"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>Creta Electric • Camera control proof</title>
<style>
body{background:#0d151f;color:#ecf4fc;font:16px/1.5 system-ui;margin:4% auto;padding:0 4%;max-width:960px}
h1{font-size:clamp(28px,5vw,48px);margin:8px 0}header{color:#61d4ef;letter-spacing:2px}
section{border-top:1px solid #304253;padding:20px 0;display:flex;flex-wrap:wrap;gap:18px}
h2{width:100%;margin:0;font-size:18px}figure{margin:0;text-align:center;max-width:100%}
figcaption,p{color:#b8c9d8}figcaption{font-size:13px}img{display:block;max-width:100%;margin:12px auto}
button{border:0;padding:0;background:none;cursor:pointer}button:focus-visible{outline:2px solid #61d4ef}
button img{margin:0}button .pressed,button:active .normal{display:none}button:active .pressed{display:block}
</style><header>SU2IEV &nbsp; / &nbsp; INDIA 260902</header><h1>Reverse camera controls</h1>
<p>Offline dark palette • Hold a button to see its pressed state. The gallery shows artwork only.
The camera feed, guidance lines, warnings and actual vehicle layout are omitted.</p><section>"""


def image(path, style=''):
    data = b64encode(path.read_bytes()).decode()
    return f'<img alt="" class="{style}" src="data:image/{path.suffix[1:]};base64,{data}">'


for key, normal, press in [('back', 'n', 'p'), ('minus', 'nor', 'push'), ('plus', 'nor', 'push'),
                           ('zoom_out', 'nor', 'push'), ('zoom_in', 'nor', 'push')]:
    base = root / 'rearcam/res/drawable-nodpi'
    html += f'<button aria-label="{key.replace("_"," ")}">'
    for suffix, style in [(normal, 'normal'), (press, 'pressed')]:
        html += image(base / f'cam_btn_{key}_{suffix}.png', style)
    html += '</button>'
titles = dict(view='View selector', back='Back', backwide='Wide back', round='Lower buttons',
              plusminus='Adjustment buttons', zoom='Zoom', bars='Brightness and contrast', checks='Selection controls')
last = ''
for line in (root / 'rearcam.list').read_text().splitlines():
    if not line or line.startswith('#'):
        continue
    group, name, path = line.split()
    if group != last:
        html += f'</section><section><h2>{titles[group]}</h2>'
        last = group
    label = Path(name).stem.removesuffix('.9')
    for prefix in ('cam_btn_', 'cam_etc_', 'co_btn_', 'bg_bottom_'):
        label = label.removeprefix(prefix)
    html += '<figure>' + image(root / path) + '<figcaption>' + label.replace('_', ' ') + '</figcaption></figure>'
(root / 'preview.html').write_text(html + '</section></html>')
