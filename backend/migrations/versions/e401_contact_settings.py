"""Private contact preferences."""
from alembic import op
import sqlalchemy as sa
revision = 'e401_contact_settings'
down_revision = 'd302_demand_pairs_modes'
branch_labels = None
depends_on = None
def upgrade():
    op.add_column('users', sa.Column('wechat', sa.String(80), nullable=False, server_default=''))
    op.add_column('users', sa.Column('show_phone', sa.Boolean(), nullable=False, server_default=sa.true()))
    op.add_column('users', sa.Column('show_wechat', sa.Boolean(), nullable=False, server_default=sa.false()))
    op.add_column('users', sa.Column('hidden_orders', sa.JSON(), nullable=False, server_default='[]'))
def downgrade():
    for name in ('hidden_orders', 'show_wechat', 'show_phone', 'wechat'):
        op.drop_column('users', name)
