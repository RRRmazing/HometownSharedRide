"""Add agreement snapshots, notice categories and driver favorites."""
from alembic import op
import sqlalchemy as sa

revision = 'f1a2b3c4d5e6'
down_revision = '7e34c110e04a'
branch_labels = None
depends_on = None


def upgrade():
    op.add_column('agreements', sa.Column('date', sa.String(10), nullable=False, server_default=''))
    op.add_column('agreements', sa.Column('time_window', sa.String(50), nullable=False, server_default=''))
    op.add_column('agreements', sa.Column('origin', sa.String(100), nullable=False, server_default=''))
    op.add_column('agreements', sa.Column('destination', sa.String(100), nullable=False, server_default=''))
    conn = op.get_bind()
    if conn.dialect.name == 'postgresql':
        conn.execute(sa.text("""
            UPDATE agreements a
            SET date = t.date, time_window = t.time_window, origin = t.origin, destination = t.destination
            FROM trips t WHERE t.id = a.trip_id
        """))
    else:
        conn.execute(sa.text("""
            UPDATE agreements SET
                date = (SELECT date FROM trips WHERE trips.id = agreements.trip_id),
                time_window = (SELECT time_window FROM trips WHERE trips.id = agreements.trip_id),
                origin = (SELECT origin FROM trips WHERE trips.id = agreements.trip_id),
                destination = (SELECT destination FROM trips WHERE trips.id = agreements.trip_id)
        """))
    op.add_column('notices', sa.Column('category', sa.String(20), nullable=False, server_default='other'))
    op.create_table(
        'driver_favorites',
        sa.Column('id', sa.Integer(), nullable=False),
        sa.Column('passenger_id', sa.Integer(), nullable=False),
        sa.Column('driver_id', sa.Integer(), nullable=False),
        sa.Column('created_at', sa.String(40), nullable=False, server_default=''),
        sa.ForeignKeyConstraint(['passenger_id'], ['users.id']),
        sa.ForeignKeyConstraint(['driver_id'], ['users.id']),
        sa.PrimaryKeyConstraint('id'),
        sa.UniqueConstraint('passenger_id', 'driver_id'),
    )


def downgrade():
    op.drop_table('driver_favorites')
    op.drop_column('notices', 'category')
    for col in ('destination', 'origin', 'time_window', 'date'):
        op.drop_column('agreements', col)
