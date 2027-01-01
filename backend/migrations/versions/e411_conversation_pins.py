"""Independent conversation pins for each participant."""
from alembic import op
import sqlalchemy as sa

revision = 'e411_conversation_pins'
down_revision = 'e410_application_photos'
branch_labels = None
depends_on = None

def upgrade():
    op.add_column('conversations', sa.Column('driver_pinned', sa.Boolean(), nullable=False, server_default=sa.false()))
    op.add_column('conversations', sa.Column('passenger_pinned', sa.Boolean(), nullable=False, server_default=sa.false()))

def downgrade():
    op.drop_column('conversations', 'passenger_pinned')
    op.drop_column('conversations', 'driver_pinned')
