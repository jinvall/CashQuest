"""SQLAlchemy PostgreSQL/SQLite models for the optional CashQuest Radar backend."""
import os
import time
from sqlalchemy import Boolean, Column, Float, Integer, String, Text, create_engine
from sqlalchemy.orm import declarative_base, sessionmaker

DATABASE_URL = os.getenv("DATABASE_URL", "sqlite:///./cashquest_radar_backend.db")

connect_args = {"check_same_thread": False} if DATABASE_URL.startswith("sqlite") else {}
engine = create_engine(DATABASE_URL, connect_args=connect_args, future=True)
SessionLocal = sessionmaker(bind=engine, autocommit=False, autoflush=False, future=True)
Base = declarative_base()


class PlatformModel(Base):
    __tablename__ = "platforms"

    id = Column(String(64), primary_key=True)
    brand_name = Column(String(200), nullable=False)
    official_website = Column(String(512), nullable=False)
    canonical_domain = Column(String(200), unique=True, nullable=False, index=True)
    ownership_info = Column(Text, nullable=True)
    operating_company = Column(String(200), nullable=True)
    country_of_operation = Column(String(120), nullable=True)
    game_categories_csv = Column(Text, default="")
    eligibility_class = Column(String(24), default="CLASS_E", index=True)
    eligibility_reason = Column(Text, default="Insufficient verified evidence.")
    verification_status = Column(String(40), default="UNVERIFIED")
    min_cashout_usd = Column(Float, nullable=True)
    published_processing_estimate = Column(String(120), nullable=True)
    free_entry_methods_summary = Column(Text, nullable=True)
    mail_in_entry_available = Column(String(24), default="UNKNOWN")
    kyc_required = Column(String(24), default="UNKNOWN")
    terms_url = Column(String(512), nullable=True)
    content_fingerprint = Column(String(64), nullable=True)
    updated_at = Column(Integer, default=lambda: int(time.time() * 1000), index=True)


class EvidenceModel(Base):
    __tablename__ = "payout_evidence"

    id = Column(String(64), primary_key=True)
    platform_id = Column(String(64), index=True, nullable=False)
    title = Column(String(256), nullable=False)
    summary = Column(Text, nullable=False)
    source_url = Column(String(512), nullable=False)
    evidence_classification = Column(String(64), nullable=False)
    evidence_category = Column(String(64), nullable=False)
    is_positive = Column(Boolean, nullable=True)
    amount_usd = Column(Float, nullable=True)
    collected_at = Column(Integer, default=lambda: int(time.time() * 1000))


def init_db() -> None:
    Base.metadata.create_all(bind=engine)
