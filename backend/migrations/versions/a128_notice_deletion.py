"""Per-account message deletion, reversible without touching journey history."""
from alembic import op
import sqlalchemy as sa

revision = 'a128_notice_deletion'
down_revision = 'f1a2b3c4d5e6'
branch_labels = None
depends_on = None

def upgrade():
    op.add_column('notices', sa.Column('deleted', sa.Boolean(), nullable=False, server_default=sa.false()))

def downgrade():
    op.drop_column('notices', 'deleted')
