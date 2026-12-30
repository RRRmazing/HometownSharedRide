"""Quote notes, private voice attachments and durable invitation state."""
from alembic import op
import sqlalchemy as sa
revision='e403_interest_voice'
down_revision='e402_order_phone'
branch_labels=None
depends_on=None
def upgrade():
    op.add_column('interests',sa.Column('last_request_key',sa.String(80),nullable=False,server_default=''))
    op.add_column('interests',sa.Column('note',sa.String(80),nullable=False,server_default=''))
    op.add_column('interests',sa.Column('invited_by_passenger',sa.Boolean(),nullable=False,server_default=sa.false()))
    op.execute("UPDATE interests SET invited_by_passenger=true WHERE source='passenger_inquiry'")
    op.create_table('interest_voice_notes',sa.Column('id',sa.Integer(),primary_key=True),sa.Column('interest_id',sa.Integer(),sa.ForeignKey('interests.id',ondelete='CASCADE'),nullable=False),sa.Column('data',sa.LargeBinary(),nullable=False),sa.Column('duration_ms',sa.Integer(),nullable=False))
    op.create_index('ix_interest_voice_notes_interest_id','interest_voice_notes',['interest_id'])
def downgrade():
    op.drop_table('interest_voice_notes')
    op.drop_column('interests','invited_by_passenger')
    op.drop_column('interests','note')
    op.drop_column('interests','last_request_key')
