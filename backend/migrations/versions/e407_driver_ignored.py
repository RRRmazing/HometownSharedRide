"""Driver can silently ignore pending passenger requests without notifying the passenger."""
from alembic import op
import sqlalchemy as sa
revision='e407_driver_ignored'
down_revision='e406_conversation_hidden'
branch_labels=None
depends_on=None

def upgrade():
    with op.batch_alter_table('agreements') as batch:
        batch.add_column(sa.Column('driver_ignored',sa.Boolean(),nullable=False,server_default=sa.false()))

def downgrade():
    with op.batch_alter_table('agreements') as batch:
        batch.drop_column('driver_ignored')
