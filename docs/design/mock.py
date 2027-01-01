from PIL import Image, ImageDraw, ImageFont, ImageFilter
import math, random

F = "/workspace/work/nav/app/src/main/res/font/"
def font(sz, bold=True):
    return ImageFont.truetype(F + ("vazirmatn_bold.ttf" if bold else "vazirmatn_regular.ttf"), sz, layout_engine=ImageFont.Layout.RAQM)

W, H = 720, 1560

def hexc(h, a=255):
    h = h.lstrip('#'); return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)

def text(d, xy, s, f, fill, anchor="ra"):
    d.text(xy, s, font=f, fill=fill, direction="rtl", language="fa", anchor=anchor)

def shadow(img, box, r, blur=18, alpha=90, off=8):
    sh = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(sh).rounded_rectangle((box[0], box[1] + off, box[2], box[3] + off), r, fill=(0, 0, 0, alpha))
    img.alpha_composite(sh.filter(ImageFilter.GaussianBlur(blur)))

def card(img, box, r, fill, outline=None, sh=True, grad=None):
    if sh: shadow(img, box, r)
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    if grad:
        g = Image.new("RGBA", (box[2] - box[0], box[3] - box[1]))
        gd = ImageDraw.Draw(g)
        c1, c2 = grad
        for i in range(g.width + g.height):
            t = i / (g.width + g.height)
            c = tuple(int(c1[k] + (c2[k] - c1[k]) * t) for k in range(4))
            gd.line([(i, 0), (0, i)], fill=c, width=2)
        m = Image.new("L", g.size, 0)
        ImageDraw.Draw(m).rounded_rectangle((0, 0, g.width - 1, g.height - 1), r, fill=255)
        layer.paste(g, (box[0], box[1]), m)
    else:
        d.rounded_rectangle(box, r, fill=fill, outline=outline, width=2 if outline else 0)
    img.alpha_composite(layer)

def mapbg(img, s):
    d = ImageDraw.Draw(img)
    d.rectangle((0, 0, W, H), fill=s["bg"])
    random.seed(4)
    # blocks / parks / water
    for _ in range(40):
        x, y = random.randint(-50, W), random.randint(0, H)
        d.rounded_rectangle((x, y, x + random.randint(60, 180), y + random.randint(50, 160)), 10, fill=s["block"])
    d.ellipse((430, 520, 760, 800), fill=s["park"])
    d.polygon([(0, 1150), (260, 1080), (420, 1250), (0, 1380)], fill=s["water"])
    def road(pts, w, col, cas):
        d.line(pts, fill=cas, width=w + 6, joint="curve")
        d.line(pts, fill=col, width=w, joint="curve")
    for y in range(120, H, 170):
        road([(0, y), (W, y + 40)], 10, s["minor"], s["casing"])
    for x in range(60, W, 190):
        road([(x, 0), (x + 60, H)], 10, s["minor"], s["casing"])
    road([(0, 700), (W, 560)], 26, s["primary"], s["casing"])
    road([(520, 0), (380, H)], 34, s["motorway"], s["casing"])
    # route
    rt = [(300, 1400), (330, 1000), (420, 760), (470, 640), (600, 580)]
    d.line(rt, fill=s["routeCasing"], width=30, joint="curve")
    d.line(rt, fill=s["route"], width=18, joint="curve")
    # user puck
    d.ellipse((300 - 26, 1250 - 26, 300 + 26, 1250 + 26), fill=(255, 255, 255, 255))
    d.ellipse((300 - 18, 1250 - 18, 300 + 18, 1250 + 18), fill=s["accent"])
    d.polygon([(300, 1228), (288, 1258), (300, 1250), (312, 1258)], fill=(255, 255, 255, 255))
    text(d, (560, 668), "بزرگراه چمران", font(22), s["label"], anchor="mm")
    text(d, (170, 640), "خیابان آزادی", font(20), s["labelMinor"], anchor="mm")

def arrow_icon(img, box, fg, bg):
    d = ImageDraw.Draw(img)
    d.rounded_rectangle(box, 30, fill=bg)
    cx = (box[0] + box[2]) // 2; cy = (box[1] + box[3]) // 2
    u = (box[2] - box[0]) / 100
    # left turn
    d.line([(cx + 10 * u, cy + 34 * u), (cx + 10 * u, cy - 2 * u), (cx - 20 * u, cy - 14 * u)], fill=fg, width=int(11 * u), joint="curve")
    d.polygon([(cx - 38 * u, cy - 20 * u), (cx - 14 * u, cy - 34 * u), (cx - 14 * u, cy + 2 * u)], fill=fg)

def gauge(img, c, r, s, speed=68):
    d = ImageDraw.Draw(img)
    shadow(img, (c[0] - r, c[1] - r, c[0] + r, c[1] + r), r, blur=14, alpha=80, off=6)
    d = ImageDraw.Draw(img)
    d.ellipse((c[0] - r, c[1] - r, c[0] + r, c[1] + r), fill=s["card"], outline=s["divider"], width=2)
    ar = r - 20
    d.arc((c[0] - ar, c[1] - ar, c[0] + ar, c[1] + ar), 135, 405, fill=s["track"], width=12)
    d.arc((c[0] - ar, c[1] - ar, c[0] + ar, c[1] + ar), 135, 135 + 270 * speed / 170, fill=s["accent"], width=12)
    text(d, (c[0], c[1] + 4), "۶۸", font(int(r * 0.62)), s["text"], anchor="mm")
    text(d, (c[0], c[1] + r * 0.5), "کیلومتر بر ساعت", font(15, False), s["dim"], anchor="mm")
    # limit sign
    lx, ly, lr = c[0] + r * 0.78, c[1] - r * 0.78, 30
    d.ellipse((lx - lr, ly - lr, lx + lr, ly + lr), fill=(255, 255, 255, 255), outline=(220, 40, 40, 255), width=7)
    text(d, (lx, ly + 2), "۶۰", font(24), (20, 20, 20, 255), anchor="mm")

def fab(img, c, r, s, glyph):
    shadow(img, (c[0] - r, c[1] - r, c[0] + r, c[1] + r), r, blur=10, alpha=70, off=5)
    d = ImageDraw.Draw(img)
    d.ellipse((c[0] - r, c[1] - r, c[0] + r, c[1] + r), fill=s["card"], outline=s["divider"], width=2)
    if glyph == "loc":
        d.ellipse((c[0] - 12, c[1] - 12, c[0] + 12, c[1] + 12), outline=s["accent"], width=4)
        d.ellipse((c[0] - 5, c[1] - 5, c[0] + 5, c[1] + 5), fill=s["accent"])
    else:
        d.rounded_rectangle((c[0] - 14, c[1] - 14, c[0] + 14, c[1] + 14), 5, outline=s["accent"], width=4)

def screen(s, name, out):
    img = Image.new("RGBA", (W, H))
    mapbg(img, s)
    d = ImageDraw.Draw(img)
    # status bar
    text(d, (W - 30, 22), "۲۲:۲۵", font(20), s["statusText"], anchor="ra")
    # banner
    bx = (24, 60, W - 24, 250)
    if s.get("bannerGrad"):
        card(img, bx, s["r"], None, grad=s["bannerGrad"])
    else:
        card(img, bx, s["r"], s["bannerBg"], outline=s.get("bannerOutline"))
    arrow_icon(img, (bx[2] - 160, bx[1] + 25, bx[2] - 20, bx[1] + 165), s["iconFg"], s["iconBg"])
    d = ImageDraw.Draw(img)
    text(d, (bx[2] - 180, bx[1] + 30), "۲۰۰ متر", font(54), s["bannerText"])
    text(d, (bx[2] - 180, bx[1] + 108), "به چپ بپیچید و وارد", font(26, False), s["bannerText2"])
    text(d, (bx[2] - 180, bx[1] + 145), "خیابان آزادی شوید", font(26), s["bannerText"])
    # mute
    d.ellipse((bx[0] + 20, bx[1] + 60, bx[0] + 90, bx[1] + 130), fill=s["iconBg"])
    d.polygon([(bx[0] + 40, bx[1] + 85), (bx[0] + 52, bx[1] + 85), (bx[0] + 66, bx[1] + 72), (bx[0] + 66, bx[1] + 118), (bx[0] + 52, bx[1] + 105), (bx[0] + 40, bx[1] + 105)], fill=s["iconFg"])
    # next-step chip
    cx0 = (W - 260, 262, W - 24, 316)
    card(img, cx0, 27, s["chip"], sh=True)
    d = ImageDraw.Draw(img)
    text(d, (cx0[2] - 20, 272), "سپس به راست", font(22), s["chipText"])
    # gauge and fabs
    gauge(img, (120, 1120), 92, s)
    fab(img, (W - 70, 1060), 40, s, "loc")
    fab(img, (W - 70, 1160), 40, s, "cam")
    # bottom sheet
    sh = (0, 1250, W, H)
    shadow(img, sh, 0, blur=22, alpha=80, off=-6)
    d = ImageDraw.Draw(img)
    d.rounded_rectangle((0, 1250, W, H + 60), s["r"] + 6, fill=s["card"])
    d.rounded_rectangle((W // 2 - 30, 1264, W // 2 + 30, 1272), 4, fill=s["dim"])
    text(d, (W - 32, 1292), "۱۴ دقیقه", font(46), s["accentText"])
    text(d, (W - 250, 1305), "۶٫۲ کیلومتر · رسیدن ۲۲:۳۹", font(24, False), s["dim"])
    text(d, (W - 32, 1366), "به: میدان آزادی", font(26), s["text"])
    # buttons
    b1 = (W - 32 - 380, 1430, W - 32, 1500)
    card(img, b1, 35, s["accent"], sh=False)
    d = ImageDraw.Draw(img)
    text(d, ((b1[0] + b1[2]) // 2, (b1[1] + b1[3]) // 2), "پایان مسیریابی", font(26), s["onAccent"], anchor="mm") if False else None
    text(d, ((b1[0] + b1[2]) // 2, (b1[1] + b1[3]) // 2 + 2), "مسیرهای دیگر", font(26), s["onAccent"], anchor="mm")
    b2 = (32, 1430, W - 32 - 400, 1500)
    d.rounded_rectangle(b2, 35, fill=s["chip"], outline=s["divider"], width=2)
    text(d, ((b2[0] + b2[2]) // 2, (b2[1] + b2[3]) // 2 + 2), "پایان", font(26), s["danger"], anchor="mm")
    # label
    lab = Image.new("RGBA", (W, 90), (0, 0, 0, 0))
    img = img.convert("RGB")
    img.save(out, quality=92)

S = {
 "A": dict(name="روز روشن مینیمال", r=30, bg=hexc("#F2F1EE"), block=hexc("#E6E3DE"), park=hexc("#D3EBD3"), water=hexc("#AFD6EE"),
   minor=hexc("#FFFFFF"), primary=hexc("#FADF93"), motorway=hexc("#F2A25C"), casing=hexc("#C9C3BA"), route=hexc("#1F6FEB"), routeCasing=hexc("#FFFFFF"),
   accent=hexc("#1F6FEB"), onAccent=hexc("#FFFFFF"), label=hexc("#2B2A33"), labelMinor=hexc("#4A5060"), statusText=hexc("#141A26"),
   bannerBg=hexc("#FFFFFF"), bannerText=hexc("#141A26"), bannerText2=hexc("#5B6475"), iconBg=hexc("#E8F0FE"), iconFg=hexc("#1F6FEB"),
   chip=hexc("#FFFFFF"), chipText=hexc("#141A26"), card=hexc("#FFFFFF"), divider=hexc("#E2E5EA"), track=hexc("#E6EAF0"), text=hexc("#141A26"),
   dim=hexc("#6B7385"), accentText=hexc("#0F9D58"), danger=hexc("#D93A3A")),
 "B": dict(name="شب رانندگی نئون", r=28, bg=hexc("#07090D"), block=hexc("#10141B"), park=hexc("#0B2019"), water=hexc("#0A2740"),
   minor=hexc("#3A404C"), primary=hexc("#E8E2C8"), motorway=hexc("#FFB020"), casing=hexc("#000000"), route=hexc("#2FD3FF"), routeCasing=hexc("#003B4D"),
   accent=hexc("#2FD3FF"), onAccent=hexc("#04121A"), label=hexc("#FFFFFF"), labelMinor=hexc("#C8CFDB"), statusText=hexc("#FFFFFF"),
   bannerGrad=(hexc("#0FB5E0"), hexc("#0A4F8A")), bannerText=hexc("#FFFFFF"), bannerText2=hexc("#D6F4FF"), iconBg=hexc("#3FA9D6"), iconFg=hexc("#FFFFFF"),
   chip=hexc("#161B24"), chipText=hexc("#FFFFFF"), card=hexc("#141821"), divider=hexc("#2A3140"), track=hexc("#262C38"), text=hexc("#FFFFFF"),
   dim=hexc("#9AA3B5"), accentText=hexc("#2FD3FF"), danger=hexc("#FF6B5E")),
 "C": dict(name="فیروزه و زر ایرانی", r=34, bg=hexc("#F6F1E7"), block=hexc("#EBE3D3"), park=hexc("#CFE6D6"), water=hexc("#9FD3D6"),
   minor=hexc("#FFFDF8"), primary=hexc("#F3D9A4"), motorway=hexc("#D98E3A"), casing=hexc("#CDBFA5"), route=hexc("#0E8C8C"), routeCasing=hexc("#FFFFFF"),
   accent=hexc("#0E8C8C"), onAccent=hexc("#FFFFFF"), label=hexc("#3A2A14"), labelMinor=hexc("#5C4A30"), statusText=hexc("#2A2016"),
   bannerGrad=(hexc("#0E8C8C"), hexc("#0A5C66")), bannerText=hexc("#FFFFFF"), bannerText2=hexc("#DDF3F1"), iconBg=hexc("#E3B766"), iconFg=hexc("#2A2016"),
   chip=hexc("#FFFDF8"), chipText=hexc("#2A2016"), card=hexc("#FFFDF8"), divider=hexc("#E7DCC6"), track=hexc("#EFE6D4"), text=hexc("#2A2016"),
   dim=hexc("#7A6A52"), accentText=hexc("#0E8C8C"), danger=hexc("#C0392B")),
 "D": dict(name="بنفش شبانهٔ مات", r=40, bg=hexc("#15121F"), block=hexc("#1E1A2C"), park=hexc("#1A2A26"), water=hexc("#1A2340"),
   minor=hexc("#3B3552"), primary=hexc("#8F7BD6"), motorway=hexc("#F07AA8"), casing=hexc("#0D0B14"), route=hexc("#B69CFF"), routeCasing=hexc("#2A1F4D"),
   accent=hexc("#B69CFF"), onAccent=hexc("#1A1130"), label=hexc("#F2EEFF"), labelMinor=hexc("#C7BFE6"), statusText=hexc("#F2EEFF"),
   bannerBg=hexc("#2A2340", 235), bannerOutline=hexc("#4A3F70"), bannerText=hexc("#F2EEFF"), bannerText2=hexc("#C7BFE6"), iconBg=hexc("#B69CFF"), iconFg=hexc("#1A1130"),
   chip=hexc("#241E36"), chipText=hexc("#F2EEFF"), card=hexc("#1F1A2E"), divider=hexc("#3A3258"), track=hexc("#332C4A"), text=hexc("#F2EEFF"),
   dim=hexc("#A59DC4"), accentText=hexc("#B69CFF"), danger=hexc("#FF7A8A")),
}
for k, s in S.items():
    screen(s, s["name"], "/workspace/work/mock/design-%s.jpg" % k)
# contact sheet with titles
tiles = [Image.open("/workspace/work/mock/design-%s.jpg" % k).resize((360, 780)) for k in S]
sheet = Image.new("RGB", (4 * 360 + 5 * 24, 780 + 110), (245, 245, 247))
d = ImageDraw.Draw(sheet)
for i, (k, t) in enumerate(zip(S, tiles)):
    x = 24 + i * (360 + 24)
    sheet.paste(t, (x, 90))
    d.text((x + 180, 45), "طرح %s · %s" % ({"A": "۱", "B": "۲", "C": "۳", "D": "۴"}[k], S[k]["name"]), font=font(24), fill=(20, 20, 30), direction="rtl", language="fa", anchor="mm")
sheet.save("/workspace/work/mock/designs-all.jpg", quality=90)
print("ok")
