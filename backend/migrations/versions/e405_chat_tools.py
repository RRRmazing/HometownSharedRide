"""Private chat attachments, order events and opt-in location sharing."""
from alembic import op
import sqlalchemy as sa
revision='e405_chat_tools'
down_revision='e404_conversations'
branch_labels=None
depends_on=None

def upgrade():
    op.add_column('interests',sa.Column('trip_id',sa.Integer(),nullable=True))
    with op.batch_alter_table('interests') as batch:batch.create_foreign_key('fk_interest_trip','trips',['trip_id'],['id'])
    op.add_column('chat_messages',sa.Column('kind',sa.String(30),nullable=False,server_default='text'))
    op.add_column('chat_messages',sa.Column('payload',sa.JSON(),nullable=False,server_default='{}'))
    op.add_column('chat_messages',sa.Column('media_data',sa.LargeBinary(),nullable=True))
    op.create_table('conversation_locations',sa.Column('conversation_id',sa.Integer(),sa.ForeignKey('conversations.id',ondelete='CASCADE'),primary_key=True),sa.Column('user_id',sa.Integer(),sa.ForeignKey('users.id'),primary_key=True),sa.Column('latitude',sa.Float(),nullable=False),sa.Column('longitude',sa.Float(),nullable=False),sa.Column('updated_at',sa.Float(),nullable=False))

def downgrade():
    with op.batch_alter_table('interests') as batch:
        batch.drop_constraint('fk_interest_trip',type_='foreignkey')
        batch.drop_column('trip_id')
    op.drop_table('conversation_locations')
    op.drop_column('chat_messages','media_data')
    op.drop_column('chat_messages','payload')
    op.drop_column('chat_messages','kind')
