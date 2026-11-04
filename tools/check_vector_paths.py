#!/usr/bin/env python3
"""校验所有 Android vector 的 pathData 是否能被 Compose 的 PathParser 解析。

为什么需要它：`ET.parse` 只检查 XML 良构，pathData 里混进一个 `R`、一个全角逗号，
文件依然是合法 XML —— 直到运行期 `painterResource` 才抛
`IllegalArgumentException: Unknown command for: R`，崩溃点离资源文件很远。

用法：
    python tools/check_vector_paths.py            # 扫全仓
    python tools/check_vector_paths.py path/to/res  # 只扫一个目录

退出码：0 全部合法，1 有非法内容（会逐条打印文件、属性名、问题片段）。
"""

from __future__ import annotations

import glob
import os
import re
import sys
import xml.etree.ElementTree as ET

ANDROID = "{http://schemas.android.com/apk/res/android}"

# SVG 路径命令及其参数个数（小写是相对坐标，参数个数相同）。
COMMAND_ARGS = {
    "M": 2, "L": 2, "H": 1, "V": 1, "C": 6, "S": 4,
    "Q": 4, "T": 2, "A": 7, "Z": 0,
}

# 数字（含科学计数法）或命令字母，注意 `1-2` / `.5.5` 这类省略分隔符的写法。
TOKEN = re.compile(r"[MmLlHhVvCcSsQqTtAaZz]|[-+]?(?:\d+\.?\d*|\.\d+)(?:[eE][-+]?\d+)?")


def check_path(data: str, where: str) -> list[str]:
    problems: list[str] = []

    junk = sorted({c for c in data if c not in "MmLlHhVvCcSsQqTtAaZz0123456789 .,+-eE\t\r\n"})
    if junk:
        problems.append(f"{where}: 非法字符 {junk}")

    tokens = TOKEN.findall(data)
    index = 0
    last_command: str | None = None
    while index < len(tokens):
        token = tokens[index]
        if token.isalpha():
            command = token
            index += 1
            last_command = command
        elif last_command is None:
            problems.append(f"{where}: 数据以数字开头（缺 M/m）")
            return problems
        else:
            # 省略命令字母的隐式重复：沿用上一条命令。
            command = last_command
            if command in "Zz":
                problems.append(f"{where}: Z 之后不能跟数字")
                return problems

        expected = COMMAND_ARGS[command.upper()]
        if expected == 0:
            continue

        count = 0
        while index < len(tokens) and not tokens[index].isalpha():
            index += 1
            count += 1
        if count == 0 or count % expected != 0:
            problems.append(
                f"{where}: 命令 {command} 需要 {expected} 的整数倍个参数，实际 {count}"
            )
            return problems

    return problems


def main(argv: list[str]) -> int:
    roots = argv[1:] or ["."]
    files: list[str] = []
    for root in roots:
        files.extend(glob.glob(os.path.join(root, "**", "res", "**", "*.xml"), recursive=True))
        files.extend(glob.glob(os.path.join(root, "res", "**", "*.xml"), recursive=True))

    files = sorted({os.path.normpath(f) for f in files if "/build/" not in f.replace("\\", "/")})
    if not files:
        print("没有找到 res 下的 XML，检查传入的路径。")
        return 1

    checked = 0
    problems: list[str] = []
    for path in files:
        try:
            tree = ET.parse(path)
        except ET.ParseError as error:
            problems.append(f"{path}: XML 解析失败 {error}")
            continue
        for index, element in enumerate(tree.getroot().iter()):
            data = element.get(ANDROID + "pathData")
            if not data:
                continue
            checked += 1
            name = element.get(ANDROID + "name") or f"#{index}"
            problems.extend(check_path(data, f"{path} [{name}]"))

    print(f"扫描 {len(files)} 个 XML，{checked} 条 pathData。")
    for problem in problems:
        print("FAIL", problem)
    print("OK" if not problems else f"{len(problems)} 处问题")
    return 0 if not problems else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
