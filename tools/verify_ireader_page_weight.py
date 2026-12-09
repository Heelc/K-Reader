"""在已打开的文字页上检查冷启动与翻回同页的字重。需要默认的左右翻页热区。"""

import argparse
import tempfile
import time
import xml.etree.ElementTree as ET
from pathlib import Path

from capture_reader_c3_baseline import (
    MAIN_ACTIVITY_CLASS, Adb, BaselineError, capture, compare_pngs,
    connected_serial, parse_bounds, require_unlocked, screen_size,
)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("book", help="当前阅读的书在书架上显示的书名")
    parser.add_argument("--package", default="io.legato.kazusa", help="阅读器包名")
    parser.add_argument("--serial", help="设备序列号")
    args = parser.parse_args()
    adb = Adb(connected_serial(args.serial))
    require_unlocked(adb)
    width, height = screen_size(adb)

    def nodes():
        data = adb.bytes("exec-out", "uiautomator", "dump", "/dev/tty")
        xml, end, _ = data.partition(b"</hierarchy>")
        return [n for n in ET.fromstring(xml + end).iter("node") if n.get("package") == args.package]

    def page_text(items):
        return next((n.get("text") for n in items if n.get("resource-id") == "reader_content"), None)

    def tap(x, y):
        adb.run("shell", "input", "tap", str(x), str(y))

    original = page_text(nodes())
    if not original:
        raise BaselineError("请先在阅读器中打开要检验的正文页")
    adb.run("shell", "am", "start", "-S", "-W", "-n", f"{args.package}/{MAIN_ACTIVITY_CLASS}",
            "-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER")
    deadline = time.monotonic() + 20
    tapped = False
    while time.monotonic() < deadline:
        items = nodes()
        if page_text(items) == original:
            break
        for node in items:
            if not tapped and args.book in (node.get("text"), node.get("content-desc")):
                tap(*parse_bounds(node.get("bounds")))
                tapped = True
                break
    else:
        raise BaselineError("冷启动后未找到书架上的目标书或未回到原页")

    with tempfile.TemporaryDirectory() as directory:
        first = Path(directory) / "首次.png"
        returned = Path(directory) / "翻回.png"
        capture(adb, first)
        tap(round(width * .87), height // 2)
        next_page = page_text(nodes())
        if not next_page or next_page == original:
            raise BaselineError("未翻到下一页，请检查翻页热区和阅读位置")
        tap(round(width * .13), height // 2)
        if page_text(nodes()) != original:
            raise BaselineError("翻回后正文与起始页不符")
        capture(adb, returned)
        crop = (width // 10, height // 4, 9 * width // 10, 3 * height // 4)
        diff = compare_pngs(first, returned, crop)
        if diff["meanAbsoluteChannelDifference"] != 0:
            raise BaselineError(f"首次与翻回同页的正文有像素变化，平均通道差为 {diff['meanAbsoluteChannelDifference']:.3f}")
        print("首次与翻回同页的正文像素完全一致")


if __name__ == "__main__":
    main()
