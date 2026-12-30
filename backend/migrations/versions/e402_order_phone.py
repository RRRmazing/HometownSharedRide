"""Separate editable order contact phone from account login."""
from alembic import op
import sqlalchemy as sa
revision='e402_order_phone'
down_revision='e401_contact_settings'
branch_labels=None
depends_on=None
def upgrade():
    op.add_column('users',sa.Column('order_phone',sa.String(30),nullable=False,server_default=''))
def downgrade():
    op.drop_column('users','order_phone')
