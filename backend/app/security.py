import hashlib
import hmac
import secrets
from datetime import datetime, timezone
from fastapi import Depends, HTTPException
from fastapi.security import HTTPAuthorizationCredentials, HTTPBearer
from sqlalchemy.orm import Session
from sqlalchemy import update
from .db import session
from .models import User, Token


def password_hash(password: str) -> str:
    salt = secrets.token_hex(16)
    digest = hashlib.pbkdf2_hmac("sha256", password.encode(), salt.encode(), 310000).hex()
    return f"{salt}${digest}"


def verify(password: str, stored: str) -> bool:
    salt, expected = stored.split("$")
    return hmac.compare_digest(expected, hashlib.pbkdf2_hmac("sha256", password.encode(), salt.encode(), 310000).hex())


bearer = HTTPBearer(auto_error=False)


def current_user(auth: HTTPAuthorizationCredentials | None = Depends(bearer), db: Session = Depends(session)):
    if not auth:
        raise HTTPException(401, "请先登录")
    token = db.get(Token, hashlib.sha256(auth.credentials.encode()).hexdigest())
    if not token or token.expires <= datetime.now(timezone.utc).isoformat():
        raise HTTPException(401, "登录已过期，请重新登录")
    user = db.get(User, token.user_id)
    if not user or user.blocked:
        raise HTTPException(403, "账号暂不可用")
    if user.account_owner_id:
        root = db.get(User, user.account_owner_id)
        if not root or root.blocked:
            raise HTTPException(403, "账号暂不可用")
    return user


def driver(user: User):
    if user.role != "driver" or user.driver_status != "approved":
        raise HTTPException(403, "仅已通过准入的车主可操作")


def passenger(user: User):
    if user.role != "passenger":
        raise HTTPException(403, "仅用户空间可操作，请先切换到用户空间")


def lock_account(db: Session, user: User):
    # Shared by approval and every operation that can create passenger work.
    db.execute(update(User).where(User.id == user.id).values(role=User.role))
    db.refresh(user)


def admin(user: User):
    if user.role != "admin":
        raise HTTPException(403, "仅管理员可操作")
