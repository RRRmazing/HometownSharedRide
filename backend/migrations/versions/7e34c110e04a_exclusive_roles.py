"""Migrate approved passengers to exclusive driver accounts without discarding rides."""
from alembic import op
import sqlalchemy as sa

revision = '7e34c110e04a'
down_revision = '3bd0b470609f'
branch_labels = None
depends_on = None


def upgrade():
    conn = op.get_bind()
    conflicts = conn.execute(sa.text("""
        SELECT u.id FROM users u
        WHERE u.role = 'passenger' AND u.driver_status = 'approved'
        AND (EXISTS (SELECT 1 FROM occurrences o WHERE o.owner_id = u.id AND o.status IN ('open', 'matched'))
             OR EXISTS (SELECT 1 FROM agreements a WHERE a.passenger_id = u.id AND a.status IN ('pending', 'confirmed')))
        ORDER BY u.id
    """)).scalars().all()
    if conflicts:
        raise RuntimeError(f"角色迁移中止：账号 {conflicts} 仍有未结束的乘客业务，请先处理；没有自动取消记录。")
    conn.execute(sa.text("UPDATE users SET role = 'driver' WHERE role = 'passenger' AND driver_status = 'approved'"))


def downgrade():
    op.get_bind().execute(sa.text("UPDATE users SET role = 'passenger' WHERE role = 'driver'"))
