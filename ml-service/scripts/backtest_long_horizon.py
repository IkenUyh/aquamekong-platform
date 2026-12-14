"""
Trung vị gb-risk-v2 có còn hơn giữ nguyên số mới nhất (persistence) ở mốc 8–14 ngày không. Chạy lại từng mùa khô như
service.train_all: mỗi mùa học trên target_day < 01/12, dự báo từng sáng của mùa, chấm trên trạm đủ 2 năm (MATURE_DAYS).

    docker compose exec ml-service python scripts/backtest_long_horizon.py

So hai trung vị: h7 = bản đang chạy (chỉ học mốc <= 7), h14 = học cả mốc <= 14. In MAE (‰) và % giảm so với persistence
theo từng mùa, từng mốc. Chỉ học trung vị (không học phân vị 20%/80%), mất vài phút CPU.
"""

import sys
from pathlib import Path

import numpy as np
import pandas as pd

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from app.early_warning.features import FEATURES, build_rows, load_panel  # noqa: E402
from app.early_warning.model import _regressor, station_codes  # noqa: E402
from app.early_warning.service import MATURE_DAYS, dry_seasons, first_salinity_days  # noqa: E402

MAX_LEAD = 14


def fit_median(rows: pd.DataFrame, max_lead: int):
    sel = rows[rows["h"] <= max_lead]
    y = np.log1p(sel["target"].to_numpy(float)) - np.log1p(sel["s0"].to_numpy(float))
    return _regressor(0.5).fit(sel[FEATURES], y)


def predict(model, rows: pd.DataFrame) -> np.ndarray:
    return np.clip(np.expm1(np.log1p(rows["s0"].to_numpy(float)) + model.predict(rows[FEATURES])), 0, None)


def main() -> None:
    panel = load_panel()
    known = build_rows(panel, max_horizon=MAX_LEAD, station_codes=station_codes(panel))
    known = known[known["target"].notna()]
    first_days = {sid: pd.Timestamp(d) for sid, d in first_salinity_days(panel).items()}
    sal = panel.loc[panel["salinity"].notna(), "day"]

    for label, start, end in dry_seasons(sal.min().date(), sal.max().date()):
        s, e = pd.Timestamp(start), pd.Timestamp(end)
        test = known[(known["issued"] >= s) & (known["issued"] <= e) & (known["target_day"] <= e)]
        test = test[(test["issued"] - test["station_id"].map(first_days)) >= pd.Timedelta(days=MATURE_DAYS)]
        if test.empty:
            continue
        train = known[known["target_day"] < s]
        test = test.assign(h7=predict(fit_median(train, 7), test), h14=predict(fit_median(train, MAX_LEAD), test))

        print(f"\n{label} ({start} – {end}, {test['station_id'].nunique()} trạm đủ 2 năm)")
        print("mốc      n  persistence     h7    h14   giảm h7   giảm h14")
        for h, g in test.groupby("h"):
            p, a, b = ((g[c] - g["target"]).abs().mean() for c in ("s0", "h7", "h14"))
            print(f"{int(h):>4} {len(g):>6} {p:12.3f} {a:6.3f} {b:6.3f} {(1 - a / p) * 100:8.1f}% {(1 - b / p) * 100:9.1f}%")


if __name__ == "__main__":
    main()
