import sys, pathlib, json, time
from playwright.sync_api import sync_playwright

html = pathlib.Path(__file__).resolve().parent.parent / "dist" / "朝夕-产品预览.html"
url = html.as_uri()
out = html.parent / "_qa"
out.mkdir(exist_ok=True)
chrome = r"C:/Program Files/Google/Chrome/Application/chrome.exe"
res = {}
with sync_playwright() as p:
    b = p.chromium.launch(executable_path=chrome, headless=True)
    page = b.new_page(viewport={"width":1440,"height":1000}, device_scale_factor=1)
    errors = []
    page.on("pageerror", lambda e: errors.append(str(e)))
    page.on("console", lambda m: errors.append(m.text) if m.type == "error" else None)
    page.goto(url, wait_until="load")
    page.wait_for_timeout(400)
    page.evaluate("""async () => { for (let y = 0; y < document.body.scrollHeight; y += 500) { window.scrollTo({ top: y, behavior: 'instant' }); await new Promise(r => setTimeout(r, 90)); } window.scrollTo({ top: 0, behavior: 'instant' }); }""")
    page.wait_for_timeout(500)
    broken = page.evaluate("Array.from(document.images).filter(i=>!i.complete||i.naturalWidth===0).map(i=>i.getAttribute('src'))")
    res["broken_images"] = broken
    res["initial"] = [page.inner_text("#wCount"), page.inner_text("#wStreak"), page.inner_text("#wCheckInner"), page.inner_text("#wNext")]
    page.click("#wCheck")
    page.wait_for_timeout(350)
    res["after_checkin"] = {
        "count": page.inner_text("#wCount"),
        "streak": page.inner_text("#wStreak"),
        "button": page.inner_text("#wCheckInner"),
        "toast": page.inner_text("#stageToast"),
        "toast_shown": page.evaluate("document.getElementById('stageToast').classList.contains('show')"),
        "confetti": page.evaluate("document.querySelectorAll('#confettiLayer .confetti').length"),
        "disabled": page.evaluate("document.getElementById('wCheck').disabled"),
    }
    for _ in range(4):
        page.click("#btnDone"); page.wait_for_timeout(120)
    res["after_all_done"] = [page.inner_text("#wCount"), page.inner_text("#wNext"), page.inner_text("#wNext"), page.inner_text("#stageToast")]
    res["bar_width"] = page.evaluate("document.getElementById('wBar').style.width")
    page.click("#btnReset"); page.wait_for_timeout(200)
    res["after_reset"] = [page.inner_text("#wCount"), page.inner_text("#wStreak"), page.inner_text("#wCheckInner"), page.evaluate("document.getElementById('wCheck').disabled")]
    page.click("#btnWall"); page.wait_for_timeout(200)
    res["wall_light"] = page.evaluate("document.getElementById('homescreen').classList.contains('wall-light')")
    page.click("#btnWall"); page.wait_for_timeout(200)
    res["wall_back"] = page.evaluate("document.getElementById('homescreen').classList.contains('wall-light')")
    page.evaluate("document.getElementById('widget').scrollIntoView({block:'start'})")
    page.wait_for_timeout(350)
    page.screenshot(path=str(out / "widget-section.png"), clip={"x":0,"y":60,"width":1440,"height":1150})
    res["desktop_overflow"] = page.evaluate("document.documentElement.scrollWidth - window.innerWidth")
    page.evaluate("window.scrollTo({top:0,behavior:'instant'})")
    page.click('.nav-links a[href="#screens"]')
    page.wait_for_timeout(900)
    res["anchor_screens_top"] = page.evaluate("Math.round(document.getElementById('screens').getBoundingClientRect().top)")
    # full page height & screenshots of key sections
    sec = page.locator("#screens")
    sec.scroll_into_view_if_needed(); page.wait_for_timeout(500)
    page.screenshot(path=str(out / "screens-section.png"))
    res["page_height"] = page.evaluate("document.body.scrollHeight")
    res["errors_desktop"] = errors[:]
    # mobile
    m = b.new_page(viewport={"width":390,"height":844}, device_scale_factor=2, is_mobile=True, has_touch=True)
    merr = []
    m.on("pageerror", lambda e: merr.append(str(e)))
    m.goto(url, wait_until="load"); m.wait_for_timeout(450)
    res["mobile_overflow"] = m.evaluate("document.documentElement.scrollWidth - window.innerWidth")
    m.screenshot(path=str(out / "mobile-top.png"))
    m.locator("#widget").scroll_into_view_if_needed(); m.wait_for_timeout(400)
    # click wall + checkin via mobile
    m.tap("#wCheck"); m.wait_for_timeout(300)
    res["mobile_after_checkin"] = [m.inner_text("#wStreak"), m.inner_text("#wCheckInner")]
    m.locator("#widget").scroll_into_view_if_needed(); m.wait_for_timeout(250)
    m.screenshot(path=str(out / "mobile-widget.png"))
    res["errors_mobile"] = merr[:]
    b.close()
print(json.dumps(res, ensure_ascii=False, indent=1))
