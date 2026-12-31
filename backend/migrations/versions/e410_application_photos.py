"""Private driver admission reference photos."""
from alembic import op
import sqlalchemy as sa

revision = 'e410_application_photos'
down_revision = 'e409_vouch_requests'
branch_labels = None
depends_on = None


def upgrade():
    op.create_table(
        'driver_application_photos',
        sa.Column('id', sa.Integer(), primary_key=True),
        sa.Column('user_id', sa.Integer(), sa.ForeignKey('users.id', ondelete='CASCADE'), nullable=False),
        sa.Column('kind', sa.String(30), nullable=False),
        sa.Column('data', sa.LargeBinary(), nullable=False),
        sa.Column('created_at', sa.String(40), nullable=False),
        sa.UniqueConstraint('user_id', 'kind'),
    )
    op.create_index('ix_driver_application_photos_user_id', 'driver_application_photos', ['user_id'])


def downgrade():
    op.drop_index('ix_driver_application_photos_user_id', table_name='driver_application_photos')
    op.drop_table('driver_application_photos')
