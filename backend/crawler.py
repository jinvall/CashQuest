"""Robots-compliant public HTTPS crawler & metadata extractor."""
import hashlib
import re
import time
from urllib.parse import urlparse
from urllib.robotparser import RobotFileParser

import httpx
from bs4 import BeautifulSoup

USER_AGENT = "CashQuestRadarResearchBot/1.0 (+https://example.invalid/bot)"


def is_safe_https_url(url: str) -> bool:
    try:
        parsed = urlparse(url)
        host = (parsed.hostname or "").lower()
        return parsed.scheme == "https" and bool(host) and host not in {
            "localhost", "127.0.0.1", "0.0.0.0", "::1", "169.254.169.254"
        }
    except Exception:
        return False


def is_allowed_by_robots(url: str) -> bool:
    try:
        parsed = urlparse(url)
        robots_url = f"{parsed.scheme}://{parsed.netloc}/robots.txt"
        rp = RobotFileParser()
        rp.set_url(robots_url)
        rp.read()
        return rp.can_fetch(USER_AGENT, url)
    except Exception:
        return True


def stable_id(prefix: str, key: str) -> str:
    return f"{prefix}_{hashlib.sha256(key.lower().strip().encode('utf-8')).hexdigest()[:16]}"


async def crawl_public_url(url: str) -> dict:
    if not is_safe_https_url(url):
        raise ValueError("Only public HTTPS URLs are allowed.")
    if not is_allowed_by_robots(url):
        raise PermissionError(f"Blocked by robots.txt policy: {url}")

    async with httpx.AsyncClient(
        timeout=15.0,
        follow_redirects=True,
        headers={"User-Agent": USER_AGENT},
    ) as client:
        resp = await client.get(url)
        resp.raise_for_status()
        html = resp.text[:1_000_000]

    soup = BeautifulSoup(html, "html.parser")
    for tag in soup(["script", "style", "noscript"]):
        tag.decompose()

    domain = urlparse(url).hostname.lower().removeprefix("www.")
    title = (soup.title.string.strip() if soup.title and soup.title.string else domain)[:160]
    body_text = re.sub(r"\s+", " ", soup.get_text(" ", strip=True))
    lower = body_text.lower()
    content_hash = hashlib.sha256(body_text[:25000].encode("utf-8")).hexdigest()

    cashout_match = re.search(
        r"(?i)(?:minimum\s+(?:redemption|cashout|withdrawal)|min\.?\s*redemption)[^$\d]{0,24}\$?\s*(\d{1,4}(?:\.\d{1,2})?)",
        body_text,
    )
    min_cashout = float(cashout_match.group(1)) if cashout_match else None

    mail_in = "YES" if any(k in lower for k in ["mail-in", "amoe", "alternative method of entry"]) else "UNKNOWN"
    kyc = "YES" if any(k in lower for k in ["identity verification", "kyc", "government-issued id"]) else "UNKNOWN"

    no_purchase = "no purchase necessary" in lower or "no purchase required" in lower
    elig_class = "CLASS_B" if (no_purchase and ("redeem" in lower or "cash prize" in lower)) else "CLASS_E"

    return {
        "id": stable_id("plat", domain),
        "brand_name": title.split(" - ")[0].split(" | ")[0][:80],
        "official_website": f"https://{domain}",
        "canonical_domain": domain,
        "eligibility_class": elig_class,
        "eligibility_reason": (
            "Public page references no-purchase sweepstakes rules & redemption."
            if elig_class == "CLASS_B"
            else "Insufficient independent evidence; flagged for manual audit."
        ),
        "verification_status": "PARTIALLY_VERIFIED" if elig_class == "CLASS_B" else "UNDER_INVESTIGATION",
        "min_cashout_usd": min_cashout,
        "mail_in_entry_available": mail_in,
        "kyc_required": kyc,
        "content_fingerprint": content_hash,
        "updated_at": int(time.time() * 1000),
    }
