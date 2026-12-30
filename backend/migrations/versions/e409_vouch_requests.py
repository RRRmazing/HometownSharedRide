"""Acquaintance requests between approved drivers share the vouches table with a status."""
from alembic import op
import sqlalchemy as sa
revision='e409_vouch_requests'
down_revision='e408_trip_series'
branch_labels=None
depends_on=None

def upgrade():
    with op.batch_alter_table('vouches') as batch:
        batch.add_column(sa.Column('status',sa.String(20),nullable=False,server_default='accepted'))

def downgrade():
    with op.batch_alter_table('vouches') as batch:
        batch.drop_column('status')
