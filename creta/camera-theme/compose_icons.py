#!/usr/bin/env python3
"""Compose ccNC grouped camera icons (69x87) and arrows (45x45) from ccNC's own assets.

Uses only ccNC's own artwork in ccnc-camera/assets/ccnc/ui/cam (never stock car files).
"""
from pathlib import Path
import sys
from PIL import Image

ICON_SIZE = (69, 87)
ARROW_SIZE = (45, 45)
MATCHED = [
    ("rear_01", "cam_ico_rear_01"),
    ("rear_02", "cam_ico_rear_02"),
    ("rear_03", "cam_ico_rear_03"),
    ("front_01", "cam_ico_front_01"),
    ("front_02", "cam_ico_front_02"),
    ("front_03", "cam_ico_front_03"),
    ("3d_view", "cam_ico_3d_view"),
    ("setting", "cam_ico_set"),
]


def fit_center(img: Image.Image, target: tuple[int, int], margin: int = 2) -> Image.Image:
    bbox = img.getbbox()
    cropped = img.crop(bbox) if bbox else img
    max_w = max(1, target[0] - 2 * margin)
    max_h = max(1, target[1] - 2 * margin)
    scale = min(max_w / cropped.width, max_h / cropped.height, 1.0)
    nw = max(1, round(cropped.width * scale))
    nh = max(1, round(cropped.height * scale))
    resized = cropped.resize((nw, nh), Image.Resampling.LANCZOS)
    canvas = Image.new("RGBA", target, (0, 0, 0, 0))
    canvas.alpha_composite(resized, ((target[0] - nw) // 2, (target[1] - nh) // 2))
    return canvas


def dim(img: Image.Image, factor: float = 0.35) -> Image.Image:
    r, g, b, a = img.split()
    a = a.point(lambda v: round(v * factor))
    return Image.merge("RGBA", (r, g, b, a))


def main() -> int:
    if len(sys.argv) != 3:
        print("usage: compose_icons.py <ccnc-cam-assets-dir> <out-dir>", file=sys.stderr)
        return 2
    assets = Path(sys.argv[1])
    out = Path(sys.argv[2])
    out.mkdir(parents=True, exist_ok=True)

    count = 0
    for role, stem in MATCHED:
        for state in ("n", "s"):
            src = assets / f"cam_ic_{role}_{state}.png"
            if not src.is_file():
                raise FileNotFoundError(f"missing ccNC asset {src}")
            with Image.open(src) as im:
                fitted = fit_center(im.convert("RGBA"), ICON_SIZE, margin=2)
                fitted.save(out / f"{stem}_{state}.png")
                count += 1
                if state == "n":
                    dim(fitted).save(out / f"{stem}_d.png")
                    count += 1

    # Arrows: closed (cam_ico_off_*) and open (cam_ico_on_*)
    for src_name, dst_stem in [
        ("cam_ic_arrow_01_n.png", "cam_ico_off"),
        ("cam_ic_arrow_02_n.png", "cam_ico_on"),
    ]:
        src = assets / src_name
        if not src.is_file():
            raise FileNotFoundError(f"missing ccNC asset {src}")
        with Image.open(src) as im:
            fitted = fit_center(im.convert("RGBA"), ARROW_SIZE, margin=4)
            fitted.save(out / f"{dst_stem}_nor.png")
            dim(fitted).save(out / f"{dst_stem}_dis.png")
            count += 2

    print(f"composed {count} ccNC camera icons and arrows")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
