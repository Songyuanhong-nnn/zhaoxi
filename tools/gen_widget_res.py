"""Generate the 4x4 habit calendar AppWidget layout, drawables and previewImage."""
from PIL import Image, ImageDraw, ImageFont
import os, math

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")
DRAWABLE = os.path.join(RES, "drawable")
LAYOUT = os.path.join(RES, "layout")
os.makedirs(DRAWABLE, exist_ok=True)
os.makedirs(LAYOUT, exist_ok=True)


def w(path, text):
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)


# ---------------------------------------------------------------- drawables
w(os.path.join(DRAWABLE, "widget_bg_calendar.xml"), '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <gradient
        android:angle="315"
        android:startColor="#FF1A4640"
        android:centerColor="#FF102E2C"
        android:endColor="#FF0A1D1E"
        android:type="linear" />
    <corners android:radius="28dp" />
</shape>
''')
w(os.path.join(DRAWABLE, "widget_tab_active.xml"), '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <solid android:color="#FFDDF26B" />
    <corners android:radius="11dp" />
</shape>
''')
w(os.path.join(DRAWABLE, "widget_tab_inactive.xml"), '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <solid android:color="#1FFFFFFF" />
    <stroke android:width="1dp" android:color="#26FFFFFF" />
    <corners android:radius="11dp" />
</shape>
''')
w(os.path.join(DRAWABLE, "widget_day_checked.xml"), '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <solid android:color="#FFDDF26B" />
    <corners android:radius="8dp" />
</shape>
''')
w(os.path.join(DRAWABLE, "widget_day_selected.xml"), '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <solid android:color="#FFFF6B4A" />
    <corners android:radius="8dp" />
</shape>
''')
w(os.path.join(DRAWABLE, "widget_day_today.xml"), '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <solid android:color="#14FFFFFF" />
    <stroke android:width="1.2dp" android:color="#FFDDF26B" />
    <corners android:radius="8dp" />
</shape>
''')
w(os.path.join(DRAWABLE, "widget_day_checked_selected.xml"), '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <solid android:color="#FFDDF26B" />
    <stroke android:width="1.6dp" android:color="#FFFF6B4A" />
    <corners android:radius="8dp" />
</shape>
''')
w(os.path.join(DRAWABLE, "widget_action_btn.xml"), '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <gradient android:angle="0" android:startColor="#FFE7F87C" android:endColor="#FFD1ED55" android:type="linear" />
    <corners android:radius="19dp" />
</shape>
''')
w(os.path.join(DRAWABLE, "widget_action_checked.xml"), '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <solid android:color="#FF254C3F" />
    <stroke android:width="1.2dp" android:color="#FFDDF26B" />
    <corners android:radius="19dp" />
</shape>
''')
w(os.path.join(DRAWABLE, "widget_action_disabled.xml"), '''<?xml version="1.0" encoding="utf-8"?>
<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">
    <solid android:color="#14FFFFFF" />
    <stroke android:width="1dp" android:color="#33FFFFFF" />
    <corners android:radius="19dp" />
</shape>
''')

# ---------------------------------------------------------------- layout
cell_style = ('android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="1" '
              'android:layout_marginStart="2dp" android:layout_marginEnd="2dp" android:gravity="center" '
              'android:includeFontPadding="false" android:maxLines="1" android:fontFamily="sans-serif-medium" '
              'android:textSize="11sp" android:textStyle="bold"')
rows = []
for r in range(6):
    cells = "\n".join(
        f'                <TextView android:id="@+id/widget_day_{r * 7 + c}" {cell_style} />'
        for c in range(7)
    )
    rows.append(f'''            <LinearLayout
                android:layout_width="match_parent"
                android:layout_height="0dp"
                android:layout_weight="1"
                android:layout_marginTop="2dp"
                android:orientation="horizontal">
{cells}
            </LinearLayout>''')
grid_rows = "\n".join(rows)


def tab_xml(index, text, active=False):
    bg = "widget_tab_active" if active else "widget_tab_inactive"
    color = "#FF14231D" if active else "#E6F7F4EC"
    weight = ' android:textStyle="bold"' if active else ""
    return f'''            <TextView
                android:id="@+id/widget_tab_{index}"
                android:layout_width="wrap_content"
                android:layout_height="25dp"
                android:layout_marginEnd="4dp"
                android:background="@drawable/{bg}"
                android:ellipsize="end"
                android:fontFamily="sans-serif-medium"
                android:gravity="center"
                android:includeFontPadding="false"
                android:maxLines="1"
                android:paddingStart="9dp"
                android:paddingEnd="9dp"
                android:text="{text}"
                android:textColor="{color}"
                android:textSize="10sp"{weight} />'''


tabs_xml = "\n".join([
    tab_xml(0, "签到学习", True),
    tab_xml(1, "运动锻炼"),
    tab_xml(2, "戒烟戒酒"),
])

layout_xml = f'''<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/widget_root"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="@drawable/widget_bg_calendar"
    android:orientation="vertical"
    android:paddingStart="14dp"
    android:paddingTop="12dp"
    android:paddingEnd="14dp"
    android:paddingBottom="11dp">

    <LinearLayout
        android:layout_width="match_parent"
        android:layout_height="27dp"
        android:gravity="center_vertical"
        android:orientation="horizontal">

        <LinearLayout
            android:id="@+id/widget_tabs"
            android:layout_width="wrap_content"
            android:layout_height="wrap_content"
            android:gravity="center_vertical"
            android:orientation="horizontal">

{tabs_xml}
        </LinearLayout>

        <TextView
            android:id="@+id/widget_more"
            android:layout_width="20dp"
            android:layout_height="24dp"
            android:fontFamily="sans-serif"
            android:gravity="center"
            android:includeFontPadding="false"
            android:text="›"
            android:textColor="#CCF7F4EC"
            android:textSize="18sp"
            android:textStyle="bold" />

        <TextView
            android:id="@+id/widget_month"
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_weight="1"
            android:fontFamily="serif"
            android:gravity="end"
            android:includeFontPadding="false"
            android:maxLines="1"
            android:text="12 月 · 2026"
            android:textColor="#FFDDF26B"
            android:textSize="12sp"
            android:textStyle="bold" />
    </LinearLayout>

    <LinearLayout
        android:id="@+id/widget_calendar"
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1"
        android:layout_marginTop="5dp"
        android:orientation="vertical">

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="16dp"
            android:orientation="horizontal">
            <TextView android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1" android:gravity="center" android:includeFontPadding="false" android:text="一" android:textColor="#80F7F4EC" android:textSize="8.5sp" />
            <TextView android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1" android:gravity="center" android:includeFontPadding="false" android:text="二" android:textColor="#80F7F4EC" android:textSize="8.5sp" />
            <TextView android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1" android:gravity="center" android:includeFontPadding="false" android:text="三" android:textColor="#80F7F4EC" android:textSize="8.5sp" />
            <TextView android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1" android:gravity="center" android:includeFontPadding="false" android:text="四" android:textColor="#80F7F4EC" android:textSize="8.5sp" />
            <TextView android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1" android:gravity="center" android:includeFontPadding="false" android:text="五" android:textColor="#80F7F4EC" android:textSize="8.5sp" />
            <TextView android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1" android:gravity="center" android:includeFontPadding="false" android:text="六" android:textColor="#CCFF8A6E" android:textSize="8.5sp" />
            <TextView android:layout_width="0dp" android:layout_height="wrap_content" android:layout_weight="1" android:gravity="center" android:includeFontPadding="false" android:text="日" android:textColor="#CCFF8A6E" android:textSize="8.5sp" />
        </LinearLayout>

        <LinearLayout
            android:layout_width="match_parent"
            android:layout_height="0dp"
            android:layout_weight="1"
            android:layout_marginTop="2dp"
            android:orientation="vertical">

{grid_rows}
        </LinearLayout>
    </LinearLayout>

    <TextView
        android:id="@+id/widget_empty"
        android:layout_width="match_parent"
        android:layout_height="0dp"
        android:layout_weight="1"
        android:fontFamily="sans-serif-medium"
        android:gravity="center"
        android:lineSpacingExtra="4dp"
        android:text="还没有习惯项目\\n点这里去创建一个"
        android:textColor="#CCF7F4EC"
        android:textSize="12sp"
        android:visibility="gone" />

    <LinearLayout
        android:id="@+id/widget_footer"
        android:layout_width="match_parent"
        android:layout_height="42dp"
        android:layout_marginTop="4dp"
        android:gravity="center_vertical"
        android:orientation="horizontal">

        <LinearLayout
            android:layout_width="0dp"
            android:layout_height="wrap_content"
            android:layout_weight="1"
            android:orientation="vertical">

            <TextView
                android:id="@+id/widget_selected"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:fontFamily="sans-serif-medium"
                android:includeFontPadding="false"
                android:maxLines="1"
                android:text="今天 · 12月22日 周二"
                android:textColor="#FFF7F4EC"
                android:textSize="11.5sp"
                android:textStyle="bold" />

            <TextView
                android:id="@+id/widget_hint"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:layout_marginTop="3dp"
                android:includeFontPadding="false"
                android:maxLines="1"
                android:text="签到学习 · 连续 0 天"
                android:textColor="#B3F7F4EC"
                android:textSize="9.5sp" />
        </LinearLayout>

        <TextView
            android:id="@+id/widget_action"
            android:layout_width="86dp"
            android:layout_height="36dp"
            android:background="@drawable/widget_action_btn"
            android:fontFamily="sans-serif-medium"
            android:gravity="center"
            android:includeFontPadding="false"
            android:maxLines="1"
            android:text="今日打卡"
            android:textColor="#FF14231D"
            android:textSize="12sp"
            android:textStyle="bold" />
    </LinearLayout>
</LinearLayout>
'''
w(os.path.join(LAYOUT, "widget_calendar.xml"), layout_xml)

# ---------------------------------------------------------------- previewImage (640x640)
W = H = 640
K = W / 300.0  # 300dp design canvas -> 640px
SS = 2


def lerp(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def font(paths, size):
    for p in paths:
        if os.path.exists(p):
            return ImageFont.truetype(p, int(round(size)))
    return ImageFont.load_default()


YAHEI_B = [r"C:\Windows\Fonts\msyhbd.ttc", r"C:\Windows\Fonts\msyh.ttc"]
YAHEI = [r"C:\Windows\Fonts\msyh.ttc", r"C:\Windows\Fonts\msyhbd.ttc"]
TNR_B = [r"C:\Windows\Fonts\timesbd.ttf", r"C:\Windows\Fonts\georgiab.ttf"]


def main():
    img = Image.new("RGBA", (W * SS, H * SS), (0, 0, 0, 0))
    bg = Image.new("RGB", (W * SS, H * SS))
    px = bg.load()
    c1, c2, c3 = (26, 70, 64), (16, 46, 44), (10, 29, 30)
    for y in range(H * SS):
        t = y / (H * SS - 1)
        c = lerp(c1, c2, t / 0.55) if t < 0.55 else lerp(c2, c3, (t - 0.55) / 0.45)
        for x in range(0, W * SS, 2):
            dist = math.hypot((x / SS - 590) / 300, (y / SS - 20) / 260)
            g = max(0.0, 1 - dist)
            cc = lerp(c, (255, 140, 90), g * g * 0.16)
            px[x, y] = cc
            if x + 1 < W * SS:
                px[x + 1, y] = cc
    mask = Image.new("L", (W * SS, H * SS), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, W * SS - 1, H * SS - 1], radius=int(28 * K * SS), fill=255)
    img.paste(bg, (0, 0), mask)
    d = ImageDraw.Draw(img)

    def X(v):
        return v * K * SS

    def box(x1, y1, x2, y2):
        return [int(X(x1)), int(X(y1)), int(X(x2)), int(X(y2))]

    def rr(x1, y1, x2, y2, r, fill, outline=None, width=0):
        d.rounded_rectangle(box(x1, y1, x2, y2), radius=int(r * K * SS), fill=fill,
                            outline=outline, width=int(width * K * SS))

    def text(x, y, s, f, fill, anchor="la"):
        d.text((X(x), X(y)), s, font=f, fill=fill, anchor=anchor)

    def tw(s, f):
        return d.textlength(s, font=f) / (K * SS)

    f_tab = font(YAHEI_B, 9.6 * K * SS)
    f_more = font(YAHEI_B, 17 * K * SS)
    f_month = font(YAHEI_B, 10.8 * K * SS)
    f_week = font(YAHEI, 8.4 * K * SS)
    f_day = font(TNR_B, 11.6 * K * SS)
    f_sel = font(YAHEI_B, 11.2 * K * SS)
    f_hint = font(YAHEI, 9.2 * K * SS)
    f_btn = font(YAHEI_B, 11.6 * K * SS)

    # tabs
    tabs = [("签到学习", True), ("运动锻炼", False), ("戒烟戒酒", False)]
    x = 14.0
    for label, active in tabs:
        width = tw(label, f_tab) + 15
        if active:
            rr(x, 12, x + width, 37, 11, (221, 242, 107, 255))
            text(x + 7.5, 24.5, label, f_tab, (20, 35, 29, 255), anchor="lm")
        else:
            rr(x, 12, x + width, 37, 11, (43, 79, 75, 255), outline=(64, 98, 93, 255), width=0.8)
            text(x + 7.5, 24.5, label, f_tab, (238, 247, 241, 235), anchor="lm")
        x += width + 4
    text(x + 4, 24.0, "›", f_more, (247, 244, 236, 205), anchor="lm")
    text(286, 24.5, "12 月 · 2026", f_month, (221, 242, 107, 255), anchor="rm")

    # weekdays
    cols = ["一", "二", "三", "四", "五", "六", "日"]
    left, right = 14.0, 286.0
    colw = (right - left) / 7
    for i, c in enumerate(cols):
        col = (247, 244, 236, 132) if i < 5 else (255, 138, 110, 214)
        text(left + i * colw + colw / 2, 52, c, f_week, col, anchor="mm")

    # grid: 6 rows filling down to footer
    grid_top, grid_bottom = 61.0, 245.0
    row_h = (grid_bottom - grid_top) / 6
    start_col = 1  # 2026-12-01 is Tuesday
    checked = {1, 2, 3, 4, 7, 8, 9, 10, 11, 14, 15, 16, 17, 18, 19, 20, 21, 22}
    selected, today = 22, 22
    num = 1
    for r in range(6):
        y1 = grid_top + r * row_h + 1.5
        y2 = grid_top + (r + 1) * row_h - 1.5
        for c in range(7):
            if r == 0 and c < start_col:
                continue
            if num > 31:
                break
            x1 = left + c * colw + 2.0
            x2 = left + (c + 1) * colw - 2.0
            is_checked = num in checked
            if is_checked and num == selected:
                rr(x1, y1, x2, y2, 8, (221, 242, 107, 255), outline=(255, 107, 74, 255), width=1.6)
                col = (20, 35, 29, 255)
            elif is_checked:
                rr(x1, y1, x2, y2, 8, (221, 242, 107, 255))
                col = (20, 35, 29, 255)
            elif num == selected:
                rr(x1, y1, x2, y2, 8, (255, 107, 74, 255))
                col = (255, 255, 255, 255)
            elif num == today:
                rr(x1, y1, x2, y2, 8, (255, 255, 255, 18), outline=(221, 242, 107, 255), width=1.2)
                col = (255, 255, 255, 255)
            elif num < today:
                col = (247, 244, 236, 218)
            else:
                col = (247, 244, 236, 146)
            text((x1 + x2) / 2, (y1 + y2) / 2 - 0.3, str(num), f_day, col, anchor="mm")
            num += 1

    # footer
    fy = 266.0
    text(14, fy, "今天 · 12月22日 周二", f_sel, (247, 244, 236, 255), anchor="lm")
    text(14, fy + 17, "签到学习 · 连续 9 天 · 本月 18 天", f_hint, (247, 244, 236, 184), anchor="lm")
    rr(200, fy - 18, 286, fy + 18, 18, (221, 242, 107, 255))
    text(243, fy, "已打卡", f_btn, (20, 35, 29, 255), anchor="mm")

    out = img.resize((W, H), Image.LANCZOS)
    out.save(os.path.join(DRAWABLE, "widget_calendar_preview.png"))
    print("widget resources generated")


if __name__ == "__main__":
    main()
