import json, pathlib, sys
f=pathlib.Path(sys.argv[1])
g=set(json.loads(f.read_text()))
for s in ["battery level","battery percentage","state of charge","range","remaining range","battery temperature","minimum cell temperature"]:
    for prefix in ["","what is my ","what is the ","what's my ","what's the "]:
        g.add(prefix+s)
g.update(["how much battery do i have", "how far can i drive", "how much range do i have", "how warm is the battery"])
f.write_text(json.dumps(sorted(g)))
