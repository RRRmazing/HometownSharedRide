"""Persist explicit return links, soft removal and per-demand ride mode."""
from alembic import op
import sqlalchemy as sa
revision = 'd302_demand_pairs_modes'
down_revision = 'b201_multi_journey_quotes'
branch_labels = None
depends_on = None

def upgrade():
    with op.batch_alter_table('occurrences') as batch:
        batch.add_column(sa.Column('source_occurrence_id', sa.Integer(), nullable=True))
        batch.add_column(sa.Column('return_of_id', sa.Integer(), nullable=True))
        batch.add_column(sa.Column('removed', sa.Boolean(), nullable=False, server_default=sa.false()))
        batch.add_column(sa.Column('ride_mode', sa.String(20), nullable=False, server_default='carpool'))
        batch.create_foreign_key('fk_occurrence_source', 'occurrences', ['source_occurrence_id'], ['id'])
        batch.create_foreign_key('fk_occurrence_return', 'occurrences', ['return_of_id'], ['id'])
    op.create_index('uq_visible_return', 'occurrences', ['return_of_id'], unique=True, sqlite_where=sa.text('removed = 0'), postgresql_where=sa.text('removed = false'))
    op.add_column('agreements', sa.Column('ride_mode', sa.String(20), nullable=False, server_default='carpool'))

def downgrade():
    op.drop_column('agreements', 'ride_mode')
    op.drop_index('uq_visible_return', table_name='occurrences')
    with op.batch_alter_table('occurrences') as batch:
        batch.drop_constraint('fk_occurrence_source', type_='foreignkey')
        batch.drop_constraint('fk_occurrence_return', type_='foreignkey')
        for name in ('source_occurrence_id', 'return_of_id', 'removed', 'ride_mode'):
            batch.drop_column(name)
