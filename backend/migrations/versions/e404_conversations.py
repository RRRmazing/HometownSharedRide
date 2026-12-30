"""Private conversation history and idempotent text/voice messages."""
from alembic import op
import sqlalchemy as sa
revision='e404_conversations'
down_revision='e403_interest_voice'
branch_labels=None
depends_on=None
def upgrade():
    op.create_table('conversations',sa.Column('id',sa.Integer(),primary_key=True),sa.Column('driver_id',sa.Integer(),sa.ForeignKey('users.id'),nullable=False),sa.Column('passenger_id',sa.Integer(),sa.ForeignKey('users.id'),nullable=False),sa.Column('occurrence_id',sa.Integer(),sa.ForeignKey('occurrences.id'),nullable=False),sa.Column('interest_id',sa.Integer(),sa.ForeignKey('interests.id',ondelete='SET NULL')),sa.Column('driver_read_id',sa.Integer(),nullable=False,server_default='0'),sa.Column('passenger_read_id',sa.Integer(),nullable=False,server_default='0'),sa.UniqueConstraint('driver_id','occurrence_id'))
    op.create_table('chat_messages',sa.Column('id',sa.Integer(),primary_key=True),sa.Column('conversation_id',sa.Integer(),sa.ForeignKey('conversations.id',ondelete='CASCADE'),nullable=False),sa.Column('sender_id',sa.Integer(),sa.ForeignKey('users.id'),nullable=False),sa.Column('text',sa.String(1000),nullable=False,server_default=''),sa.Column('voice_data',sa.LargeBinary()),sa.Column('duration_ms',sa.Integer(),nullable=False,server_default='0'),sa.Column('created_at',sa.String(40),nullable=False),sa.Column('request_key',sa.String(80),nullable=False),sa.UniqueConstraint('conversation_id','sender_id','request_key'))
    op.create_index('ix_chat_messages_conversation_id','chat_messages',['conversation_id'])
def downgrade():
    op.drop_table('chat_messages');op.drop_table('conversations')
