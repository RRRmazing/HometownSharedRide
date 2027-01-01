"""Independent role profiles linked to the original login account; no data moves."""
from alembic import op
import sqlalchemy as sa

revision = 'e412_role_spaces'
down_revision = 'e411_conversation_pins'
branch_labels = None
depends_on = None


def upgrade():
    bind = op.get_bind()
    constraints = sa.inspect(bind).get_unique_constraints('users')
    phone_unique = next(c for c in constraints if c['column_names'] == ['phone'])
    # SQLite's original unnamed UNIQUE requires a naming convention on reflection.
    with op.batch_alter_table('users', naming_convention={'uq': 'uq_%(table_name)s_%(column_0_name)s'}) as batch:
        batch.add_column(sa.Column('account_owner_id', sa.Integer(), nullable=True))
        batch.create_foreign_key('fk_users_account_owner', 'users', ['account_owner_id'], ['id'])
        batch.drop_constraint(phone_unique['name'] or 'uq_users_phone', type_='unique')
        batch.create_unique_constraint('uq_account_role_space', ['account_owner_id', 'role'])
        batch.create_check_constraint('ck_role_space_owner', "account_owner_id IS NULL OR (account_owner_id <> id AND role IN ('passenger', 'driver'))")
    op.create_index('uq_login_phone', 'users', ['phone'], unique=True,
                    postgresql_where=sa.text('account_owner_id IS NULL'), sqlite_where=sa.text('account_owner_id IS NULL'))


def downgrade():
    if op.get_bind().execute(sa.text('SELECT id FROM users WHERE account_owner_id IS NOT NULL LIMIT 1')).first():
        raise RuntimeError('Role spaces contain user data; refusing destructive downgrade')
    op.drop_index('uq_login_phone', table_name='users')
    with op.batch_alter_table('users') as batch:
        batch.drop_constraint('ck_role_space_owner', type_='check')
        batch.drop_constraint('uq_account_role_space', type_='unique')
        batch.drop_constraint('fk_users_account_owner', type_='foreignkey')
        batch.drop_column('account_owner_id')
        batch.create_unique_constraint('users_phone_key', ['phone'])
