"""Driver trip series: shared group id and explicit return-trip link."""
from alembic import op
import sqlalchemy as sa
revision='e408_trip_series'
down_revision='e407_driver_ignored'
branch_labels=None
depends_on=None

def upgrade():
    with op.batch_alter_table('trips') as batch:
        batch.add_column(sa.Column('group_id',sa.Integer(),nullable=False,server_default='0'))
        batch.add_column(sa.Column('return_of_id',sa.Integer(),nullable=True))
        batch.create_foreign_key('fk_trip_return','trips',['return_of_id'],['id'])
    op.execute('UPDATE trips SET group_id = id WHERE group_id = 0')

def downgrade():
    with op.batch_alter_table('trips') as batch:
        batch.drop_constraint('fk_trip_return',type_='foreignkey')
        batch.drop_column('return_of_id')
        batch.drop_column('group_id')
