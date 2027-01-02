#!/usr/bin/env python3
"""Fetch completed GitHub Actions job logs and produce a compact failure report."""

from __future__ import annotations

import json
import os
import re
import sys
import urllib.error
import urllib.request
from pathlib import Path


API_VERSION = "2022-11-28"
FAILURE_PATTERN = re.compile(
    r"(?:\bFAIL:|\bERROR:|Traceback \(most recent call last\)|"
    r"AssertionError:|KeyError:|ImportError:|ModuleNotFoundError:|"
    r"\berror:|##\[error\]|FAILED \(|BUILD FAILED|Execution failed|"
    r"Exception:|\bfatal:|Could not |not found|timed out)",
    re.IGNORECASE,
)


def api_headers(token: str) -> dict[str, str]:
    return {
        "Accept": "application/vnd.github+json",
        "Authorization": f"Bearer {token}",
        "X-GitHub-Api-Version": API_VERSION,
        "User-Agent": "LumaVeil-Workflow-Diagnostics",
    }


def get_json(url: str, token: str) -> dict:
    request = urllib.request.Request(url, headers=api_headers(token))
    with urllib.request.urlopen(request, timeout=45) as response:
        return json.loads(response.read().decode("utf-8"))


def download_job_log(url: str, token: str) -> bytes:
    """Follow GitHub's 302 manually; never forward the API token to the log host."""
    request = urllib.request.Request(url, headers=api_headers(token))

    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, req, fp, code, msg, headers, newurl):
            return None

    opener = urllib.request.build_opener(NoRedirect)
    try:
        response = opener.open(request, timeout=45)
    except urllib.error.HTTPError as error:
        if error.code != 302:
            raise
        location = error.headers.get("Location")
        if not location:
            raise RuntimeError("GitHub returned a log redirect without a Location header.")
        with urllib.request.urlopen(location, timeout=90) as log_response:
            return log_response.read()
    else:
        with response:
            return response.read()


def safe_filename(value: str) -> str:
    cleaned = re.sub(r"[^A-Za-z0-9._-]+", "-", value).strip("-._")
    return (cleaned or "job")[:80]


def extract_failure_excerpt(log_text: str, max_lines: int = 100) -> list[str]:
    """Return a bounded set of error lines with nearby context."""
    lines = log_text.splitlines()
    selected: set[int] = set()
    for index, line in enumerate(lines):
        if FAILURE_PATTERN.search(line):
            selected.update(range(max(0, index - 2), min(len(lines), index + 5)))

    if not selected:
        return lines[-min(max_lines, 40):]

    output: list[str] = []
    previous = -2
    for index in sorted(selected):
        if len(output) >= max_lines:
            output.append("... excerpt truncated; see the full job log file ...")
            break
        if index > previous + 1:
            output.append("...")
        output.append(lines[index])
        previous = index
    return output


def fetch_all_jobs(repo: str, run_id: str, token: str) -> list[dict]:
    jobs: list[dict] = []
    page = 1
    while True:
        url = (
            f"https://api.github.com/repos/{repo}/actions/runs/{run_id}/jobs"
            f"?per_page=100&page={page}"
        )
        batch = get_json(url, token).get("jobs", [])
        jobs.extend(batch)
        if len(batch) < 100:
            break
        page += 1
    return jobs


def render_report(run: dict, jobs: list[dict], log_paths: dict[int, Path],
                  log_errors: dict[int, str]) -> str:
    report = [
        "# LumaVeil workflow failure diagnostics",
        "",
        f"- **Workflow:** {run.get('name', 'Unknown workflow')}",
        f"- **Run:** #{run.get('run_number', '?')} (ID {run.get('id', '?')})",
        f"- **Result:** {run.get('conclusion') or run.get('status')}",
        f"- **Branch:** {run.get('head_branch', 'unknown')}",
        f"- **Commit:** {run.get('head_sha', '')}",
        f"- **Event:** {run.get('event', 'unknown')}",
        f"- **Attempt:** {run.get('run_attempt', 1)}",
        f"- **Run page:** {run.get('html_url', '')}",
        "",
        "## Failed jobs and steps",
        "",
    ]

    failed_jobs = [
        job for job in jobs
        if job.get("conclusion") not in (None, "success", "skipped")
    ]
    failed_steps_total = 0

    if not failed_jobs:
        report.append("The run failed, but no failed job was returned by the Jobs API.")
        report.append("Check the raw workflow log files in this diagnostics artifact.")
    else:
        for job in failed_jobs:
            report.append(
                f"### {job.get('name', 'Unnamed job')} — "
                f"{job.get('conclusion') or job.get('status')}"
            )
            report.append("")
            failed_steps = [
                step for step in job.get("steps", [])
                if step.get("conclusion") == "failure"
            ]
            if failed_steps:
                failed_steps_total += len(failed_steps)
                for step in failed_steps:
                    report.append(
                        f"- **Failed step {step.get('number', '?')}:** "
                        f"{step.get('name', 'Unnamed step')}"
                    )
            else:
                report.append("- No individual failed step was returned; inspect the job log.")
            report.append("")

            job_id = job.get("id")
            if job_id in log_errors:
                report.append(f"**Log download error:** {log_errors[job_id]}")
                report.append("")
            elif job_id in log_paths:
                report.append(f"**Full log file:** {log_paths[job_id].as_posix()}")
                excerpt = extract_failure_excerpt(
                    log_paths[job_id].read_text(encoding="utf-8", errors="replace")
                )
                report.extend(["**Relevant error output:**", ""])
                report.extend("    " + line for line in excerpt)
                report.append("")

    report.extend([
        "## Summary",
        "",
        f"- Failed jobs: **{len(failed_jobs)}**",
        f"- Failed steps: **{failed_steps_total}**",
        f"- Downloaded job logs: **{len(log_paths)}**",
        f"- Log download errors: **{len(log_errors)}**",
        "",
        "Full plain-text logs and machine-readable run/job JSON are included in this artifact.",
        "",
    ])
    return "\n".join(report)


def set_output(name: str, value: str) -> None:
    output_path = os.environ.get("GITHUB_OUTPUT")
    if output_path:
        with open(output_path, "a", encoding="utf-8") as output:
            output.write(f"{name}={value}\\n")


def main() -> int:
    token = os.environ.get("GITHUB_TOKEN", "")
    repo = os.environ.get("GITHUB_REPOSITORY", "")
    run_id = os.environ.get("SOURCE_RUN_ID", "")
    if not token or not repo or not run_id:
        print("GITHUB_TOKEN, GITHUB_REPOSITORY and SOURCE_RUN_ID are required.", file=sys.stderr)
        return 2

    output = Path(os.environ.get("DIAGNOSTICS_DIR", "diagnostics"))
    logs_dir = output / "job-logs"
    logs_dir.mkdir(parents=True, exist_ok=True)

    run_url = f"https://api.github.com/repos/{repo}/actions/runs/{run_id}"
    output.mkdir(parents=True, exist_ok=True)
    report_path = output / "report.md"
    report_path.write_text(
        "# LumaVeil workflow diagnostics\\n\\nLog collection has not completed.\\n",
        encoding="utf-8",
    )
    set_output("has_failure", "true")

    run = get_json(run_url, token)
    if run.get("conclusion") != "failure":
        conclusion = run.get("conclusion") or run.get("status") or "unknown"
        report = (
            "# LumaVeil workflow diagnostics\\n\\n"
            f"No failure report required: source run {run_id} concluded as {conclusion}.\\n"
        )
        report_path.write_text(report, encoding="utf-8")
        summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
        if summary_path:
            with open(summary_path, "a", encoding="utf-8") as summary:
                summary.write(report)
        set_output("has_failure", "false")
        print(report)
        return 0

    jobs = fetch_all_jobs(repo, run_id, token)

    log_paths: dict[int, Path] = {}
    log_errors: dict[int, str] = {}
    for job in jobs:
        if job.get("conclusion") in (None, "success", "skipped"):
            continue
        job_id = int(job["id"])
        name = safe_filename(job.get("name", "job"))
        destination = logs_dir / f"{name}-{job_id}.txt"
        try:
            log_bytes = download_job_log(
                f"https://api.github.com/repos/{repo}/actions/jobs/{job_id}/logs",
                token,
            )
            destination.write_bytes(log_bytes)
            log_paths[job_id] = destination
        except Exception as error:
            log_errors[job_id] = f"{type(error).__name__}: {error}"

    (output / "run.json").write_text(
        json.dumps(run, indent=2, sort_keys=True) + "\n", encoding="utf-8"
    )
    (output / "jobs.json").write_text(
        json.dumps(jobs, indent=2, sort_keys=True) + "\n", encoding="utf-8"
    )
    (output / "log-download-errors.json").write_text(
        json.dumps(log_errors, indent=2, sort_keys=True) + "\n", encoding="utf-8"
    )

    report = render_report(run, jobs, log_paths, log_errors)
    (output / "report.md").write_text(report, encoding="utf-8")
    summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary_path:
        with open(summary_path, "a", encoding="utf-8") as summary:
            summary.write(report)
    print(report)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
