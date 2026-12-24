# QR-87 — Rush predictor demonstration

**Ticket:** [QR-87](https://github.com/blackwhissh/qr-startup/issues/102) · Cycle 16 Optional · Research only

## Assumptions

- The ticket asks for a backtest on authorized sales data. This page uses a labeled demonstration sample, not a live till.
- Weeks 1–3 train the check. Week 4 is the holdout.
- The weekday baseline predicts the training average for the same weekday and hour.
- The comparison model predicts the training average for the same hour on any weekday.
- If the baseline error is lower or equal, the page abstains and shows no forecast.

## Behavior

- `/manage/rush` stores the labeled sample in the desk database on first open.
- The page records both holdout errors.
- Another location does not see this sample.
