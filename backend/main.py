"""CashQuest Radar Optional Backend API (FastAPI + SQLAlchemy + Scheduler)."""
import logging
import time
from contextlib import asynccontextmanager
from typing import List, Optional

from apscheduler.schedulers.asyncio import AsyncIOScheduler
from fastapi import Depends, FastAPI, HTTPException, Query
from pydantic import BaseModel
from sqlalchemy import text
from sqlalchemy.orm import Session

from crawler import crawl_public_url
from models import EvidenceModel, PlatformModel, SessionLocal, init_db

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
logger = logging.getLogger("cashquest.api")

scheduler = AsyncIOScheduler()


def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


@asynccontextmanager
async def lifespan(_: FastAPI):
    init_db()
    scheduler.start()
    yield
    scheduler.shutdown(wait=False)


app = FastAPI(
    title="CashQuest Radar Backend API",
    version="1.0.0",
    description="Optional backend crawler, PostgreSQL persistence, and incremental sync API.",
    lifespan=lifespan,
)


class DiscoveryRunRequest(BaseModel):
    seed_urls: List[str] = []
    queries: List[str] = []
    max_pages: int = 20


@app.get("/api/v1/health")
def health(db: Session = Depends(get_db)):
    try:
        db.execute(text("SELECT 1"))
        db_ok = True
    except Exception:
        db_ok = False
    return {"status": "ok", "version": "1.0.0", "database_connected": db_ok}


@app.get("/api/v1/sync")
def sync_since(since: int = Query(0, ge=0), db: Session = Depends(get_db)):
    platforms = db.query(PlatformModel).filter(PlatformModel.updated_at >= since).all()
    evidence = db.query(EvidenceModel).filter(EvidenceModel.collected_at >= since).all()
    return {
        "server_time": int(time.time() * 1000),
        "platforms": [
            {
                "id": p.id,
                "brand_name": p.brand_name,
                "official_website": p.official_website,
                "canonical_domain": p.canonical_domain,
                "ownership_info": p.ownership_info,
                "operating_company": p.operating_company,
                "country_of_operation": p.country_of_operation,
                "game_categories": [c for c in (p.game_categories_csv or "").split(",") if c],
                "eligibility_class": p.eligibility_class,
                "eligibility_reason": p.eligibility_reason,
                "verification_status": p.verification_status,
                "min_cashout_usd": p.min_cashout_usd,
                "published_processing_estimate": p.published_processing_estimate,
                "free_entry_methods_summary": p.free_entry_methods_summary,
                "mail_in_entry_available": p.mail_in_entry_available,
                "kyc_required": p.kyc_required,
                "terms_url": p.terms_url,
                "updated_at": p.updated_at,
            }
            for p in platforms
        ],
        "evidence": [
            {
                "id": e.id,
                "platform_id": e.platform_id,
                "title": e.title,
                "summary": e.summary,
                "source_url": e.source_url,
                "evidence_classification": e.evidence_classification,
                "evidence_category": e.evidence_category,
                "is_positive": e.is_positive,
                "amount_usd": e.amount_usd,
                "collected_at": e.collected_at,
            }
            for e in evidence
        ],
    }


@app.post("/api/v1/discovery/run")
async def run_discovery(req: DiscoveryRunRequest, db: Session = Depends(get_db)):
    ingested = 0
    errors = []
    for url in req.seed_urls[: req.max_pages]:
        try:
            data = await crawl_public_url(url)
            existing = db.get(PlatformModel, data["id"])
            if existing:
                for k, v in data.items():
                    if v is not None:
                        setattr(existing, k, v)
            else:
                db.add(PlatformModel(**data))
            db.commit()
            ingested += 1
        except Exception as exc:
            logger.warning("Crawl error for %s: %s", url, exc)
            errors.append({"url": url, "error": str(exc)})
    return {"ingested": ingested, "errors": errors, "server_time": int(time.time() * 1000)}
