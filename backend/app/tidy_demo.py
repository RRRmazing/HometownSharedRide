"""Retired cleanup command: the three phone-retained cards are now the default.

Kept as a harmless compatibility entry point for older local setup instructions.
It no longer cancels demands or creates history.
"""
import json


def tidy(db):
    return {'retired': True, 'reason': 'three_phone_retained_cards_are_default'}


def main():
    print(json.dumps(tidy(None)))


if __name__ == '__main__':
    main()
