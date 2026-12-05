import unittest
from app.services.claude_client import (
    _build_mock_explanation,
    _extract_business_data,
)

class TestDynamicMockExplanation(unittest.TestCase):
    def test_kpi_explanation_uses_actual_values(self):
        data = {
            "metrics": {
                "revenue": 150000,
                "grossProfit": 45000,
                "inventoryValue": 80000,
            }
        }

        explanation = _build_mock_explanation(
            "KPI Summary",
            data,
            "en",
        )

        self.assertIn("150000", explanation)
        self.assertIn("45000", explanation)
        self.assertIn("80000", explanation)

    def test_demand_explanation_uses_product_data(self):
        data = {
            "rows": [
                {
                    "productName": "Product A",
                    "totalDemand": 120,
                    "averageDailyDemand": 4,
                    "onHand": 50,
                    "suggestedReplenishment": 70,
                    "demandSource": "ISSUE_OUT",
                }
            ]
        }

        explanation = _build_mock_explanation(
            "Demand Insights",
            data,
            "en",
        )

        self.assertIn("Product A", explanation)
        self.assertIn("120", explanation)
        self.assertIn("50", explanation)
        self.assertIn("70", explanation)
        self.assertIn("ISSUE_OUT", explanation)
        # self.assertIn("sales integration", explanation)
        self.assertIn("Sales integration is still pending.", explanation)

    def test_arabic_explanation_uses_arabic_intro(self):
        data = {
            "metrics": {
                "revenue": 150000,
            }
        }

        explanation = _build_mock_explanation(
            "KPI Summary",
            data,
            "ar",
        )

        self.assertIn("شرح تجريبي", explanation)
        self.assertIn("150000", explanation)

    def test_prompt_data_is_extracted(self):
        prompt = """
Feature: KPI Summary

Requested response language: en

<business_data>
{"metrics": {"revenue": 150000}}
</business_data>

Explain the supplied information.
"""

        feature, data = _extract_business_data(prompt)

        self.assertEqual(feature, "KPI Summary")
        self.assertEqual(data["metrics"]["revenue"], 150000)

    def test_different_payloads_produce_different_explanations(self):
        first = _build_mock_explanation(
            "KPI Summary",
            {"metrics": {"revenue": 1000}},
            "en",
        )

        second = _build_mock_explanation(
            "KPI Summary",
            {"metrics": {"revenue": 9000}},
            "en",
        )

        self.assertNotEqual(first, second)
        self.assertIn("1000", first)
        self.assertIn("9000", second)

if __name__ == "__main__":
    unittest.main()
