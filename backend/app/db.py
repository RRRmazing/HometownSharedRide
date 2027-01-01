import os
from sqlalchemy import create_engine, event
from sqlalchemy.orm import DeclarativeBase, sessionmaker


class Base(DeclarativeBase):
    pass


DATABASE_URL = os.getenv("DATABASE_URL", "sqlite:///./hometown.db")
engine = create_engine(DATABASE_URL, connect_args={"check_same_thread": False, "timeout": 30} if DATABASE_URL.startswith("sqlite") else {}, pool_pre_ping=True)
if DATABASE_URL.startswith("sqlite"):
    @event.listens_for(engine, "connect")
    def configure_sqlite(connection, _):
        connection.execute("PRAGMA foreign_keys=ON")
        connection.execute("PRAGMA journal_mode=WAL")

SessionLocal = sessionmaker(engine, expire_on_commit=False)


def session():
    from .demo_installations import installation_schema
    schema = installation_schema.get()
    bind = engine.execution_options(schema_translate_map={None:schema}) if schema else engine
    with SessionLocal(bind=bind) as db:
        if schema:
            @event.listens_for(db, 'after_begin')
            def scoped_search_path(db_session, transaction, connection):
                connection.exec_driver_sql(f'SET LOCAL search_path TO "{schema}"')
        try:
            yield db
        except Exception:
            db.rollback()
            raise
