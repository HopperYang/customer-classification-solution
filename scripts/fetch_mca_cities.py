#!/usr/bin/env python3
"""从民政部国家地名信息库拉取行政区划，生成 H1 城市种子（前四位）。

权威入口（用户确认）：
  https://dmfw.mca.gov.cn/XzqhVersionPublish.html

数据接口（同一站点）：
  https://dmfw.mca.gov.cn/9095/xzqh/getList?code=&maxLevel=2

用法：
  python3 scripts/fetch_mca_cities.py
  # 写出 backend/rating-service/src/main/resources/cities-seed.json
"""

from __future__ import annotations

import json
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "backend/rating-service/src/main/resources/cities-seed.json"
API = "https://dmfw.mca.gov.cn/9095/xzqh/getList?code=&maxLevel=2"
SOURCE_PAGE = "https://dmfw.mca.gov.cn/XzqhVersionPublish.html"


def fetch() -> dict:
    # curl 对部分环境的 MCA 证书链更稳妥
    result = subprocess.run(
        ["curl", "-sS", "-m", "120", API, "-H", "User-Agent: Mozilla/5.0"],
        check=True,
        capture_output=True,
        text=True,
    )
    return json.loads(result.stdout)


def to_cities(payload: dict) -> list[dict]:
    root = payload.get("data") or {}
    cities: dict[str, dict] = {}
    for prov in root.get("children") or []:
        pcode = str(prov.get("code", ""))[:2]
        pname = prov.get("name") or ""
        is_muni = prov.get("type") == "直辖市" or pcode in {"11", "12", "31", "50"}
        for child in prov.get("children") or []:
            code = str(child.get("code", ""))
            code4 = code[:4]
            if len(code4) != 4 or not code4.isdigit() or code4 in cities:
                continue
            if is_muni:
                name = "重庆市（县）" if code4 == "5002" else pname
            else:
                name = child.get("name") or code4
            cities[code4] = {
                "cityCode": code4,
                "cityName": name,
                "provinceCode": pcode,
                "provinceName": pname,
            }
    return [cities[k] for k in sorted(cities)]


def main() -> int:
    print(f"source page: {SOURCE_PAGE}")
    print(f"fetching: {API}")
    payload = fetch()
    rows = to_cities(payload)
    if len(rows) < 100:
        print(f"unexpected city count: {len(rows)}", file=sys.stderr)
        return 1
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(rows, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {len(rows)} cities -> {OUT.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
