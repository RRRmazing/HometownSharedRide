"""Per-user hidden conversation entries (reappear when a new message arrives)."""
from alembic import op
import sqlalchemy as sa
revision='e406_conversation_hidden'
down_revision='e405_chat_tools'
branch_labels=None
depends_on=None

def upgrade():
    op.add_column('conversations',sa.Column('driver_hidden_id',sa.Integer(),nullable=False,server_default='-1'))
    op.add_column('conversations',sa.Column('passenger_hidden_id',sa.Integer(),nullable=False,server_default='-1'))

def downgrade():
    op.drop_column('conversations','passenger_hidden_id')
    op.drop_column('conversations','driver_hidden_id')
