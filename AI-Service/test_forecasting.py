from datetime import date, timedelta
from unittest import TestCase
from unittest.mock import patch

from fastapi.testclient import TestClient
from pydantic import ValidationError

from app.config import settings
from app.main import app
from app.routers.forecast import ForecastRequest
from app.services.forecasting import AVERAGE, NAIVE, RIDGE, SBA, SEASONAL, SMOOTH, forecast, metrics, predict


def request(values, **overrides):
    start = date(2025, 1, 1)
    fields = {"observations": [{"date": start + timedelta(days=i), "quantity": q}
                               for i, q in enumerate(values)],
              "frequency": "DAILY", "horizon": 7}
    return ForecastRequest.model_validate(fields | overrides)


class ForecastTest(TestCase):
    def test_constant_demand_reproducible_and_baseline_wins_ties(self):
        sample = request([10] * 240, horizon=90)
        result = forecast(sample)
        self.assertEqual(result, forecast(sample))
        self.assertEqual((result["status"], result["selectedModel"], result["total"]),
                         ("FORECAST", NAIVE, 900))
        self.assertTrue(all(score["mae"] == 0 for score in result["models"]))

    def test_trend_candidates_improve_and_stay_nonnegative(self):
        for values in (list(range(1, 100)), list(range(99, 0, -1))):
            with self.subTest(start=values[0]):
                result = forecast(request(values))
                self.assertEqual(result["selectedModel"], RIDGE)
                self.assertLess(next(m["mae"] for m in result["models"] if m["name"] == RIDGE),
                                result["models"][0]["mae"])
                self.assertTrue(all(point["quantity"] >= 0 for point in result["forecast"]))

    def test_daily_seasonal_beats_average(self):
        result = forecast(request([2, 5, 1, 6, 0, 15, 24] * 12))
        self.assertEqual((result["selectedModel"], result["total"]), (SEASONAL, 53))
        self.assertEqual(result["models"][-1]["mae"], 0)
        self.assertIsNone(result["models"][-1]["mape"])
        self.assertEqual([row["name"] for row in result["models"]], [NAIVE, AVERAGE, SMOOTH, RIDGE, SEASONAL])

    def test_zero_and_intermittent(self):
        result = forecast(request([0] * 45))
        self.assertEqual(result["total"], 0)
        self.assertIsNone(result["models"][0]["wape"])
        intermittent = forecast(request([0, 0, 0, 9] * 15))
        self.assertTrue(all(point["quantity"] >= 0 for point in intermittent["forecast"]))
        self.assertIsNotNone(intermittent["models"][0]["wape"])
        self.assertIsNone(intermittent["models"][0]["mape"])

    def test_gaps_stay_unknown_and_fit_only_recent_suffix(self):
        result = forecast(request([50] * 15 + [None, 2, 2, 2, 2]))
        self.assertIsNone(result["history"][15]["quantity"])
        self.assertEqual((result["usableBuckets"], result["total"], result["status"]),
                         (4, 14, "LIMITED_BASELINE"))
        self.assertEqual(forecast(request([2] * 30 + [None]))["status"], "INSUFFICIENT_DATA")

    def test_weekly_partial_buckets(self):
        result = forecast(request([2] * 85, frequency="WEEKLY", horizon=30))
        self.assertIsNone(result["history"][0]["quantity"])
        self.assertEqual([p["days"] for p in result["forecast"]], [7, 7, 7, 7, 2])
        self.assertEqual(result["total"], 60)

    def test_lead_time_shortage_reorder_and_safety_stock_gate(self):
        sample = request([10] * 110, available=18, leadTimeDays=3, serviceLevel=90, stockoutEvidenceComplete=True)
        plan = forecast(sample)["inventoryPlan"]
        self.assertAlmostEqual(plan["stockCoverageDays"], 1.8)
        self.assertEqual((plan["shortage"], plan["replenishment"]), (52, 52))
        self.assertEqual((plan["reorderPoint"], plan["safetyStock"], plan["reorderNow"]), (30, 0, True))
        self.assertIsNone(forecast(sample.model_copy(update={"stockoutDays": 1}))["inventoryPlan"]["safetyStock"])
        self.assertIsNone(forecast(sample.model_copy(update={"stockoutEvidenceComplete": False}))["inventoryPlan"]["safetyStock"])
        self.assertEqual(forecast(request([10] * 240, stockoutDays=1, horizon=90))["status"], "INSUFFICIENT_DATA")
        self.assertEqual(forecast(request([1] * 80, horizon=90))["status"], "INSUFFICIENT_DATA")

    def test_validation_and_exact_metrics(self):
        with self.assertRaises(ValidationError):
            request([1], observations=[{"date": "2025-01-01", "quantity": 1}, {"date": "2025-01-03", "quantity": 4}])
        with self.assertRaises(ValidationError):
            request([float("nan")])
        result = metrics([2, 4], [1, 2])
        self.assertEqual((result["mae"], result["wape"], result["mape"]), (1.5, 50, 50))
        self.assertAlmostEqual(result["rmse"], 2.5 ** .5)

    def test_fold_prediction_cannot_see_its_holdout(self):
        values = [10] * 50
        initial = forecast(request(values))
        original = initial["holdout"]["backtest"][-1]
        values[-1] = 1000
        updated = forecast(request(values))
        revised = updated["holdout"]["backtest"][-1]
        self.assertEqual(initial["models"], updated["models"])
        self.assertEqual(original["predicted"], revised["predicted"])
        self.assertEqual(revised["actual"], 1000)
        self.assertEqual(predict(RIDGE, [22] * 20, 2, 7), [22, 22])

    def test_sba_uses_positive_sizes_and_interarrival_gaps(self):
        self.assertAlmostEqual(predict(SBA, [0, 0, 0, 8] * 5, 1, 7)[0], 1.85)
        result = forecast(request([0, 0, 0, 8] * 60, horizon=30, stockoutEvidenceComplete=True))
        self.assertEqual(result["selectionMetric"], "horizonMae")
        self.assertIn(SBA, [m["name"] for m in result["models"]])
        self.assertLess(next(m["horizonMae"] for m in result["models"] if m["name"] == SBA),
                        result["models"][0]["horizonMae"])
        self.assertTrue(all(m["name"] != SBA for m in forecast(request([4] * 70))["models"]))

    def test_partial_week_uses_real_daily_holdout_and_prorated_prediction(self):
        values = [2] * 350
        values[-5:] = [100] * 5  # Beyond the last two days of the 30-day weekly audit.
        audit = forecast(request(values, frequency="WEEKLY", horizon=30))["holdout"]
        self.assertEqual(audit["backtest"][-1]["actual"], 4)
        self.assertEqual(audit["backtest"][-1]["predicted"], 4)
        self.assertEqual(audit["horizonMae"], 0)

    def test_limited_confidence_suppresses_definitive_reorder_signal(self):
        result = forecast(request([10] * 100, available=5, leadTimeDays=3))
        self.assertEqual(result["confidence"], "LIMITED")
        self.assertEqual(result["inventoryPlan"]["reorderPoint"], 30)
        self.assertIsNone(result["inventoryPlan"]["reorderNow"])
        self.assertIsNone(result["inventoryPlan"]["safetyStock"])

    def test_internal_auth_and_forecast_without_provider(self):
        from pydantic import SecretStr
        sample = request([5] * 14).model_dump(mode="json")
        with patch.object(settings, "ai_service_token", SecretStr("isolated-test-key")), \
                patch.object(settings, "ai_mock_mode", False), patch.object(settings, "anthropic_api_key", None):
            client = TestClient(app)
            self.assertEqual(client.post("/ai/forecast", json=sample).status_code, 401)
            valid = client.post("/ai/forecast", headers={"Authorization": "Bearer isolated-test-key"}, json=sample)
        self.assertEqual(valid.status_code, 200)
        self.assertEqual(valid.json()["total"], 35)

