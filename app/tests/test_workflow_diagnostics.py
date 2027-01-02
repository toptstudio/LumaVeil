import importlib.util
import tempfile
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / ".github" / "scripts" / "report_android_failure.py"
SPEC = importlib.util.spec_from_file_location("report_android_failure", SCRIPT)
REPORTER = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(REPORTER)


class WorkflowDiagnosticsTests(unittest.TestCase):
    def test_failure_excerpt_captures_failed_test_and_assertion(self):
        log = "\n".join([
            "step started",
            "FAIL: test_stop_filter (tests.TestFilter)",
            "Traceback (most recent call last):",
            "  File \"test.py\", line 8, in test_stop_filter",
            "AssertionError: window was still attached",
            "step completed with exit code 1",
        ])
        excerpt = "\n".join(REPORTER.extract_failure_excerpt(log))
        self.assertIn("FAIL: test_stop_filter", excerpt)
        self.assertIn("AssertionError: window was still attached", excerpt)

    def test_failure_excerpt_falls_back_to_recent_tail(self):
        excerpt = REPORTER.extract_failure_excerpt("one\ntwo\nthree", max_lines=2)
        self.assertEqual(excerpt, ["two", "three"])

    def test_job_filename_is_safe_and_nonempty(self):
        self.assertEqual(REPORTER.safe_filename("Build / Android: APK"), "Build-Android-APK")
        self.assertEqual(REPORTER.safe_filename("///"), "job")

    def test_diagnostics_workflow_is_automatic_and_can_inspect_old_runs(self):
        workflow_path = ROOT / ".github" / "workflows" / "android-failure-diagnostics.yml"
        workflow = workflow_path.read_text(encoding="utf-8")
        self.assertIn("workflow_run:", workflow)
        self.assertIn("Android Build and Security Review", workflow)
        self.assertIn("workflow_dispatch:", workflow)
        self.assertIn("run_id:", workflow)
        self.assertIn("actions: read", workflow)
        self.assertIn("report_android_failure.py", workflow)
        self.assertIn("steps.collect.outputs.has_failure", workflow)

    def test_report_names_failed_step_and_downloaded_log(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory) / "job.txt"
            path.write_text("FAIL: test_sample\nAssertionError: expected value", encoding="utf-8")
            report = REPORTER.render_report(
                {"id": 123, "run_number": 9, "conclusion": "failure", "html_url": "https://github.com/example"},
                [{
                    "id": 44,
                    "name": "Build",
                    "conclusion": "failure",
                    "steps": [{"number": 6, "name": "Run tests", "conclusion": "failure"}],
                }],
                {44: path},
                {},
            )
        self.assertIn("**Failed step 6:** Run tests", report)
        self.assertIn("FAIL: test_sample", report)
        self.assertIn("Failed jobs: **1**", report)


if __name__ == "__main__":
    unittest.main()
