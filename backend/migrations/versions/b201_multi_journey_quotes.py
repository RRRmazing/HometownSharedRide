"""Independent journeys, private quotes and explicit contact grants."""
from alembic import op
import sqlalchemy as sa

revision = 'b201_multi_journey_quotes'
down_revision = 'a128_notice_deletion'
branch_labels = None
depends_on = None


def upgrade():
    op.add_column('demand_groups', sa.Column('request_key', sa.String(80), nullable=True))
    op.add_column('demand_groups', sa.Column('request_hash', sa.String(64), nullable=False, server_default=''))
    with op.batch_alter_table('demand_groups') as batch:
        batch.create_unique_constraint('uq_demand_request', ['owner_id', 'request_key'])
    for col in [sa.Column('note', sa.String(80), nullable=False, server_default=''), sa.Column('date_flexible', sa.Boolean(), nullable=False, server_default=sa.false()), sa.Column('date_end', sa.String(10), nullable=False, server_default=''), sa.Column('revision', sa.Integer(), nullable=False, server_default='1')]:
        op.add_column('occurrences', col)
    op.add_column('interests', sa.Column('total_price_cents', sa.Integer(), nullable=True))
    op.add_column('interests', sa.Column('demand_revision', sa.Integer(), nullable=False, server_default='1'))
    op.add_column('agreements', sa.Column('total_price_cents', sa.Integer(), nullable=True))
    op.add_column('agreements', sa.Column('contact_shared', sa.Boolean(), nullable=False, server_default=sa.false()))
    op.add_column('interests', sa.Column('contact_shared', sa.Boolean(), nullable=False, server_default=sa.false()))
    op.add_column('interests', sa.Column('source', sa.String(30), nullable=False, server_default='driver_interest'))
    op.create_table('contact_grants', sa.Column('id', sa.Integer(), primary_key=True), sa.Column('kind', sa.String(20), nullable=False), sa.Column('record_id', sa.Integer(), nullable=False), sa.Column('opened_by', sa.Integer(), sa.ForeignKey('users.id'), nullable=False), sa.Column('created_at', sa.String(40), nullable=False), sa.UniqueConstraint('kind', 'record_id'))


def downgrade():
    op.drop_table('contact_grants')
    op.drop_column('interests', 'source')
    op.drop_column('agreements', 'contact_shared')
    op.drop_column('interests', 'contact_shared')
    op.drop_column('agreements', 'total_price_cents')
    op.drop_column('interests', 'demand_revision')
    op.drop_column('interests', 'total_price_cents')
    for name in ('revision', 'date_end', 'date_flexible', 'note'):
        op.drop_column('occurrences', name)
    with op.batch_alter_table('demand_groups') as batch:
        batch.drop_constraint('uq_demand_request', type_='unique')
    op.drop_column('demand_groups', 'request_hash')
    op.drop_column('demand_groups', 'request_key')
