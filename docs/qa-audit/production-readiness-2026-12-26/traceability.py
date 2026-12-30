"""Build a criterion-to-test inventory from this run's Surefire evidence."""

import argparse
import csv
import re
import xml.etree.ElementTree as ET
from collections import defaultdict
from pathlib import Path


CRITERION = re.compile(r"(?<![A-Za-z0-9])AC[-_]([A-Z]+)[-_](\d{2}[a-z]?)((?:[-_](?:to[-_])?\d{2}[a-z]?)*)")


def criteria_in(text):
    criteria = set()
    for area, first, suffix in CRITERION.findall(text):
        tokens = re.split(r"[-_]", f"{first}{suffix}")
        for index, token in enumerate(tokens):
            if token == "to":
                start, end = map(int, (tokens[index - 1], tokens[index + 1]))
                criteria.update(f"AC-{area}-{number:02}" for number in range(start + 1, end))
            else:
                criteria.add(f"AC-{area}-{token}")
    return criteria


def collect_test_results(reports):
    results = defaultdict(list)
    for report in sorted(reports.glob("TEST-*.xml")):
        for test in ET.parse(report).iter("testcase"):
            name = test.attrib["name"]
            status = "passed"
            if test.find("failure") is not None or test.find("error") is not None:
                status = "failed"
            elif test.find("skipped") is not None:
                status = "skipped"
            for criterion in criteria_in(name):
                results[criterion].append((status, f"{test.attrib['classname']}.{name}"))
    return results


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("requirements", type=Path)
    parser.add_argument("reports", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()

    results = collect_test_results(args.reports)
    with args.output.open("w", encoding="utf-8", newline="") as output:
        writer = csv.writer(output)
        writer.writerow(["Criterion", "Business rule references", "Passed named tests", "Failed named tests",
                         "Skipped named tests", "Surefire evidence"])
        for line in args.requirements.read_text(encoding="utf-8").splitlines():
            if not line.startswith("| AC-"):
                continue
            _, raw_criterion, _ = line.split("|", 2)
            _, rules, _ = line.rsplit("|", 2)
            criterion = raw_criterion.strip()
            matches = results[criterion]
            counts = [sum(status == outcome for status, _ in matches)
                      for outcome in ("passed", "failed", "skipped")]
            writer.writerow([criterion, rules.strip(), *counts,
                             "; ".join(f"{status}: {name}" for status, name in matches)])


if __name__ == "__main__":
    main()
