#!/usr/bin/env python3
"""Probe guozaoke.com pages/endpoints and report their current contract as JSON.

Use this before changing any App code. Unauthenticated probes of write endpoints
(e.g. /favorite) are safe: the server returns user_not_login instead of mutating data.

Examples:
  python3 probe_site.py https://www.guozaoke.com/ \
      --selectors ".topic-item,div.ui-header"
  python3 probe_site.py https://www.guozaoke.com/t/135230 \
      --selectors ".J_topicFavorite,div.topic-detail"
  python3 probe_site.py "https://www.guozaoke.com/favorite?topic_id=135230"
  python3 probe_site.py https://www.guozaoke.com/t/135230 --cookie-file /tmp/cookies.txt
"""

import argparse
import json
import re
import sys
from urllib.error import HTTPError
from urllib.request import Request, urlopen

DEFAULT_UA = (
    "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/120 Mobile Safari/537.36"
)
JSON_KEYS = ("success", "message", "voted", "count", "changed")


def selector_token(selector):
    """Reduce a simple CSS selector to a token usable for a raw HTML substring check."""
    tokens = re.findall(r"[\w-]+", selector)
    return tokens[-1] if tokens else selector


def parse_cookie_file(path):
    """Accept a Cookie header string, a JSON object, or a Netscape cookie file."""
    if not path:
        return ""
    with open(path, encoding="utf-8") as handle:
        raw = handle.read().strip()
    if not raw:
        return ""
    if raw.startswith("{"):
        try:
            parsed = json.loads(raw)
            return "; ".join("%s=%s" % (k, v) for k, v in parsed.items())
        except ValueError:
            pass
    if "\t" in raw and not raw.startswith("#"):
        pairs = []
        for line in raw.splitlines():
            if not line or line.startswith("#"):
                continue
            fields = line.split("\t")
            if len(fields) >= 7:
                pairs.append("%s=%s" % (fields[5], fields[6]))
        return "; ".join(pairs)
    return raw


def probe(url, ua, cookie, selectors, timeout):
    """Probe one URL and return a contract snapshot dictionary."""
    headers = {
        "User-Agent": ua,
        "Accept": "text/html,application/json,application/xhtml+xml,*/*",
    }
    if cookie:
        headers["Cookie"] = cookie

    request = Request(url, headers=headers)
    try:
        with urlopen(request, timeout=timeout) as response:
            status = response.status
            final_url = response.geturl()
            raw_body = response.read()
            response_headers = dict(response.headers)
    except HTTPError as error:
        status = error.code
        final_url = error.geturl()
        raw_body = error.read()
        response_headers = dict(error.headers)
    except Exception as error:  # network failure, DNS, TLS, timeout
        return {"url": url, "error": "%s: %s" % (type(error).__name__, error)}

    text = raw_body.decode("utf-8", "replace")
    snapshot = {
        "url": url,
        "status": status,
        "final_url": final_url,
        "redirected_to_login": "/login" in final_url,
        "location": response_headers.get("Location"),
        "content_type": response_headers.get("Content-Type", ""),
    }

    stripped = text.lstrip()
    if stripped.startswith("{") or stripped.startswith("["):
        try:
            payload = json.loads(stripped)
            snapshot["body_type"] = "json"
            if isinstance(payload, dict):
                snapshot["body_summary"] = {
                    key: payload[key] for key in JSON_KEYS if key in payload
                }
            else:
                snapshot["body_summary"] = {"items": len(payload)}
        except ValueError:
            snapshot["body_type"] = "text"
    else:
        snapshot["body_type"] = "html"
        title_match = re.search(r"<title[^>]*>(.*?)</title>", text, re.S | re.I)
        if title_match:
            snapshot["title"] = re.sub(r"\s+", " ", title_match.group(1)).strip()
        snapshot["selectors"] = {
            selector: (selector_token(selector) in text) for selector in selectors
        }

    snapshot["body_excerpt"] = re.sub(r"\s+", " ", text)[:500]
    return snapshot


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("urls", nargs="+", help="One or more URLs to probe")
    parser.add_argument(
        "--selectors", default="", help="Comma-separated CSS selectors to check in HTML"
    )
    parser.add_argument("--cookie", default="", help="Raw Cookie header value")
    parser.add_argument("--cookie-file", default="", help="File containing cookies")
    parser.add_argument("--ua", default=DEFAULT_UA, help="User-Agent header value")
    parser.add_argument("--timeout", type=int, default=20, help="Per-request timeout")
    args = parser.parse_args()

    selectors = [item.strip() for item in args.selectors.split(",") if item.strip()]
    cookie = args.cookie or parse_cookie_file(args.cookie_file)

    results = [
        probe(url, args.ua, cookie, selectors, args.timeout) for url in args.urls
    ]
    print(json.dumps(results, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
