#!/usr/bin/env python3
"""Compose the v1.0.0 release artwork.

Layers: AI-generated dark keyart background -> left darkening overlay ->
gradient headline (Smiley Sans) + Noto Sans CJK body text -> rotated phone
screen card carrying the real inner-screen AOD screenshot with teal glow.

Usage: make_release_art.py <bg.png> <screenshot.png> <fontdir> <outdir>
Outputs: release-hero-1280x640.png, release-post-1600x900.png
"""
import os
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

TEAL = (94, 232, 214)
PINK = (244, 130, 222)
ICE = (150, 215, 243)
DARK = (6, 9, 15)


def font(path, size):
    return ImageFont.truetype(path, size)


def text_size(draw, text, f):
    b = draw.textbbox((0, 0), text, font=f)
    return b[2] - b[0], b[3] - b[1], b


def h_gradient(w, h, stops):
    """Horizontal multi-stop gradient as RGB image."""
    img = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(img)
    for x in range(w):
        t = x / max(w - 1, 1)
        for i in range(len(stops) - 1):
            t0, c0 = stops[i]
            t1, c1 = stops[i + 1]
            if t0 <= t <= t1:
                k = (t - t0) / max(t1 - t0, 1e-6)
                c = tuple(round(c0[j] + (c1[j] - c0[j]) * k) for j in range(3))
                d.line([(x, 0), (x, h)], fill=c)
                break
        else:
            d.line([(x, 0), (x, h)], fill=stops[-1][1])
    return img


def gradient_text(base, pos, text, f, stops, glow=None, glow_alpha=110):
    """Paste gradient-filled text at pos; optional soft glow behind it."""
    w, h, _ = text_size(ImageDraw.Draw(base), text, f)
    if glow:
        mask = Image.new("L", (w + 80, h + 80), 0)
        ImageDraw.Draw(mask).text((40, 40), text, fill=255, font=f)
        mask = mask.filter(ImageFilter.GaussianBlur(18))
        tint = Image.new("RGBA", mask.size, glow + (255,))
        layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
        layer.paste(tint, (pos[0] - 40, pos[1] - 40), mask)
        a = layer.getchannel("A").point(lambda v: int(v * glow_alpha / 255))
        layer.putalpha(a)
        base.alpha_composite(layer)
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).text((0, 0), text, fill=255, font=f)
    grad = h_gradient(w, h, stops)
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    layer.paste(grad, pos, mask)
    base.alpha_composite(layer)


def pill(base, pos, text, f, pad_x, pad_y, stroke, fill, text_color, dot=None):
    """Rounded pill composited with alpha (ImageDraw writes RGBA raw, so
    semi-transparent fills must go through a layer + alpha_composite)."""
    w, h, _ = text_size(ImageDraw.Draw(base), text, f)
    pw, ph = w + pad_x * 2 + (16 if dot else 0), h + pad_y * 2
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    d.rounded_rectangle([pos[0], pos[1], pos[0] + pw, pos[1] + ph],
                        ph // 2, fill=fill, outline=stroke, width=2)
    x = pos[0] + pad_x
    if dot:
        cy = pos[1] + ph // 2
        d.ellipse([x, cy - 5, x + 10, cy + 5], fill=dot)
        x += 16
    d.text((x, pos[1] + pad_y), text, fill=text_color, font=f)
    base.alpha_composite(layer)
    return pw, ph


def rounded_card(base, img, pos, size, radius, rotation, glow_color,
                 border_a=60, caption=None, cap_font=None):
    """Rounded, rotated image card with outer glow, thin border and an
    optional in-card caption chip (drawn before rotation)."""
    w, h = size
    card = img.resize((w, h), Image.LANCZOS).convert("RGBA")
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, w - 1, h - 1], radius, fill=255)
    card.putalpha(mask)
    bd = ImageDraw.Draw(card)
    bd.rounded_rectangle([1, 1, w - 2, h - 2], radius - 1,
                         outline=(255, 255, 255, border_a), width=2)
    if caption and cap_font:
        cw, chh, _ = text_size(bd, caption, cap_font)
        px, py = 14, 9
        x0 = w - cw - px * 2 - 16
        y0 = h - chh - py * 2 - 16
        cl = Image.new("RGBA", card.size, (0, 0, 0, 0))
        cd = ImageDraw.Draw(cl)
        cd.rounded_rectangle([x0, y0, x0 + cw + px * 2, y0 + chh + py * 2],
                             (chh + py * 2) // 2,
                             fill=(8, 14, 18, 200), outline=(255, 255, 255, 70),
                             width=2)
        cd.ellipse([x0 + 10, y0 + (chh + py * 2) // 2 - 5,
                    x0 + 20, y0 + (chh + py * 2) // 2 + 5], fill=TEAL + (255,))
        cd.text((x0 + 26, y0 + py), caption, fill=(205, 232, 234, 235), font=cap_font)
        card.alpha_composite(cl)
    if rotation:
        card = card.rotate(rotation, expand=True,
                           resample=Image.Resampling.BICUBIC)
    cw, ch = card.size
    gm = Image.new("L", (cw + 120, ch + 120), 0)
    gm.paste(card.getchannel("A"), (60, 60))
    gm = gm.filter(ImageFilter.GaussianBlur(26))
    glow = Image.new("RGBA", gm.size, glow_color + (255,))
    glayer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    glayer.paste(glow, (pos[0] - 60, pos[1] - 30), gm)
    ga = glayer.getchannel("A").point(lambda v: int(v * 0.55))
    glayer.putalpha(ga)
    base.alpha_composite(glayer)
    base.alpha_composite(card, pos)


def crop_bars(img, thresh=14):
    """Crop near-black side bars (foldable screenshot chrome)."""
    g = img.convert("L")
    w, h = g.size
    px = g.load()
    col_mean = [sum(px[x, y] for y in range(0, h, 4)) / (h // 4) for x in range(w)]
    row_mean = [sum(px[x, y] for x in range(0, w, 4)) / (w // 4) for y in range(h)]
    left = next((x for x in range(w) if col_mean[x] > thresh), 0)
    right = next((x for x in range(w - 1, 0, -1) if col_mean[x] > thresh), w - 1)
    top = next((y for y in range(h) if row_mean[y] > thresh), 0)
    bottom = next((y for y in range(h - 1, 0, -1) if row_mean[y] > thresh), h - 1)
    return img.crop((left, top, right + 1, bottom + 1))


def render(bg_path, shot_path, fdir, outdir, W, H, cfg, out_name):
    fb = os.path.join(fdir, "NotoSansCJKsc-Bold.otf")
    fr = os.path.join(fdir, "NotoSansCJKsc-Regular.otf")
    fs = os.path.join(fdir, "SmileySans-Oblique.ttf")

    base = Image.open(bg_path).convert("RGBA")
    bw, bh = base.size
    s = max(W / bw, H / bh)
    base = base.resize((round(bw * s), round(bh * s)), Image.LANCZOS)
    base = base.crop(((base.width - W) // 2, (base.height - H) // 2,
                      (base.width - W) // 2 + W, (base.height - H) // 2 + H))

    shade = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    sd = ImageDraw.Draw(shade)
    edge = int(W * 0.66)
    for x in range(edge):
        a = int(205 * (1 - x / edge) ** 1.4)
        sd.line([(x, 0), (x, H)], fill=DARK + (a,))
    for y in range(int(H * 0.82), H):
        a = int(150 * (y - H * 0.82) / (H * 0.18))
        sd.line([(0, y), (W, y)], fill=DARK + (a,))
    base.alpha_composite(shade)

    c = cfg

    # badge
    pill(base, (c["badge"], c["badge_y"]), c["badge_text"], font(fb, c["badge_f"]),
         18, 10, TEAL + (200,), (10, 26, 30, 200), TEAL + (255,), dot=TEAL + (255,))

    # headline
    gradient_text(base, (c["head_x"], c["head_y"]), c["head"], font(fs, c["head_f"]),
                  [(0.0, TEAL), (0.55, ICE), (1.0, PINK)], glow=TEAL, glow_alpha=90)

    # two-line subline
    d = ImageDraw.Draw(base)
    d.text((c["head_x"], c["sub1_y"]), c["sub1"], fill=(228, 240, 246, 240),
           font=font(fb, c["sub_f"]))
    d.text((c["head_x"], c["sub2_y"]), c["sub2"], fill=(178, 200, 210, 225),
           font=font(fr, c["sub2_f"]))

    # feature chips (outlined, dark fill)
    x = c["head_x"]
    for label in c["chips"]:
        w_, _ = pill(base, (x, c["chip_y"]), label, font(fr, c["chip_f"]),
                     14, 8, TEAL + (130,), (10, 22, 28, 180), (196, 236, 230, 235))
        x += w_ + 12

    # footer
    d.text((c["head_x"], c["foot_y"]), c["foot"], fill=(150, 185, 198, 225),
           font=font(fr, c["foot_f"]))

    # phone screen card with real AOD screenshot
    shot = crop_bars(Image.open(shot_path).convert("RGB"))
    aspect = shot.width / shot.height
    ch = c["card_h"]
    cw = round(ch * aspect)
    rounded_card(base, shot, (c["card_x"], c["card_y"]), (cw, ch),
                 radius=max(18, ch // 14), rotation=c["card_rot"],
                 glow_color=(70, 220, 205), caption=c["caption"],
                 cap_font=font(fr, c["cap_f"]))

    out = os.path.join(outdir, out_name)
    base.convert("RGB").save(out, "PNG", optimize=True)
    print("wrote", out, base.size)


CFG_1280 = dict(
    badge=64, badge_y=88, badge_f=26, badge_text="v1.0.0 · 现已发布",
    head_x=64, head_y=168, head_f=100, head="内屏全屏 AOD",
    sub1_y=306, sub2_y=344, sub_f=27, sub2_f=24,
    sub1="Xiaomi 18 Fold · HyperOS 4 / Android 17",
    sub2="LSPosed 模块 · 双重门禁，一次绕过",
    chip_y=398, chip_f=20, chips=["纯 Hook 实现", "免改系统分区", "卸载即还原"],
    foot_y=576, foot_f=18, foot="GitHub · RedSTARO/xiaomi18fold-full-aod-lsposed",
    card_x=640, card_y=100, card_h=410, card_rot=5,
    caption="实机截图", cap_f=17,
)

CFG_1600 = dict(
    badge=80, badge_y=124, badge_f=31, badge_text="v1.0.0 · 现已发布",
    head_x=80, head_y=228, head_f=126, head="内屏全屏 AOD",
    sub1_y=420, sub2_y=468, sub_f=33, sub2_f=29,
    sub1="Xiaomi 18 Fold · HyperOS 4 / Android 17",
    sub2="LSPosed 模块 · 双重门禁，一次绕过",
    chip_y=530, chip_f=24, chips=["纯 Hook 实现", "免改系统分区", "卸载即还原"],
    foot_y=806, foot_f=22, foot="GitHub · RedSTARO/xiaomi18fold-full-aod-lsposed",
    card_x=860, card_y=170, card_h=480, card_rot=5,
    caption="实机截图", cap_f=21,
)


def main():
    bg, shot, fdir, outdir = sys.argv[1:5]
    os.makedirs(outdir, exist_ok=True)
    render(bg, shot, fdir, outdir, 1280, 640, CFG_1280, "release-hero-1280x640.png")
    render(bg, shot, fdir, outdir, 1600, 900, CFG_1600, "release-post-1600x900.png")


if __name__ == "__main__":
    main()
