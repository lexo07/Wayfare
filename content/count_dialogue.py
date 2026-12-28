"""Count the English lines and story openings in a built Wayfare JAR."""

import argparse
import json
import re
from collections import defaultdict
from zipfile import ZipFile

# A greeting addressed to a different guest is still one line. Punctuation,
# capitalization, extra spaces and curly quotes don't earn another entry.
def words(line):
    return ' '.join(re.findall(r'\w+', line.casefold().replace('’', '').replace("'", '')))


def story(key):
    """Return the collection, stable story ID, and the purpose of this line."""
    parts = key.split('.')
    field = parts[-1]
    if parts[0] == 'talk':
        if '.chat.' in key:
            return 'Guests', key[5:].split('.chat.')[0], 'line'
        if field.startswith('note'):
            return None
        role = 'start' if field == 'chat' else (
            'choice' if field.startswith(('topic','choice','followup','later','replyTo','askAgain')) else 'line')
        return 'Guests', '.'.join(parts[1:-1]), role
    if parts[0] == 'neighbor':
        has_extra = field in ('ask','end','follow')
        role = 'start' if field == 'question' else (
            'choice' if field.startswith('choice') or field in ('ask','follow') else 'line')
        return 'Village', '.'.join(parts[1:-2 if has_extra else -1]), role
    if parts[0] == 'friends':
        role = 'start' if parts[2:] == ['0','a'] else (
            'choice' if field in ('topic','questiona','questionb') else 'line')
        return 'Pairs', parts[1], role
    if key.startswith(('moment.', 'bag.moment.')):
        role = 'start' if field == 'prompt' else (
            'choice' if field in ('label', 'later', 'pick1', 'pick2') else 'line')
        return 'Little moments', key.rsplit('.', 1)[0], role
    return None


def other_speech(key, retired):
    """Additional spoken text. Exclude player labels, written notes, item text,
    old-save aliases and instructions, even when written in the first person."""
    group, *rest = key.split('.')
    if group == 'bag':
        if rest[0] == 'topic':
            return rest[-1] == 'story'
        return rest[0] not in ('bye', 'chat', 'moment', 'trade')
    if group == 'dropin':
        return len(rest) == 3 and rest[1] != 'take'
    if group == 'news':
        return len(rest) == 3 and rest[1] != 'ask'
    if group == 'farewell':
        return rest[-1] == 'answer'
    if group == 'check':
        return rest[1] != 'cook'
    if group == 'memory':
        return rest[0] not in retired and rest[-1] in ('memoryNote','memoryNoteEnd')
    if group == 'favor':
        return rest[0] not in retired and rest[-1] in ('ask','reply','remind','thanks','after','askBack')
    if group == 'errands':
        return rest[0] in ('replacement','noRoom','closed','check','full','villager','watch')
    return group in (
        'rude','grand','shy','neighborly','curious','dry','story','village','visit','watch',
        'company','aside','arrive','arrival','gift','cuddle','sentby','brought','catchup','welcome',
        'parting','again','taste','patience','slow','late','voice','request','waiting','tastes',
        'simple','wolfWait','hungry','petpay','favoriteCat','shortThanks','referralThanks',
        'partyThanks','nextThanks','catHomecoming','longWay','pieYes','pieNo'
    )


def count(jar):
    with ZipFile(jar) as pack:
        strings = json.loads(pack.read('assets/wayfare/lang/en_us.json'))
        errands = dict(line.split('|')[:2] for line in pack.read('wayfare-favors.txt').decode().splitlines())
        retired = {key for key, job in errands.items() if job == 'legacy'}
        requests = [row.split('|') for row in pack.read('wayfare-requests.txt').decode().splitlines()]
        assert {row[0] for row in requests} == set(errands) - retired
        guests = {row.split()[0] for row in pack.read('wayfare-stories.txt').decode().splitlines()}
    starts = defaultdict(dict)
    keys = defaultdict(set)
    spoken, choices, other = set(), set(), set()
    for name, line in strings.items():
        if not name.startswith('wayfare.'):
            continue
        key = name.removeprefix('wayfare.')
        entry = story(key)
        if entry is None:
            if other_speech(key, retired):
                other.add(words(line))
            continue
        group, index, role = entry
        keys[group].add(index)
        if role == 'start':
            assert index not in starts[group], key
            starts[group][index] = words(line)
        (choices if role == 'choice' else spoken).add(words(line))
    assert set(starts['Guests']) == guests
    for group, ids in keys.items():
        assert ids == set(starts[group]), (group, ids ^ set(starts[group]))
    openings = {line for group in starts.values() for line in group.values()}
    assert len(openings) == sum(map(len, starts.values())), 'Repeated story opening'
    return {
        **{group: len(items) for group, items in starts.items()},
        'Stories including little moments': len(openings),
        'Spoken lines within stories': len(spoken),
        'Player prompts and choices within stories': len(choices),
        'Spoken lines across the English catalogue': len(spoken | other),
        'Errand foundations': len(errands) - len(retired),
        'Written requests': len(requests),
        'Requests including quantities and distances': sum(
            1 + (int(row[6]) - int(row[5])) // int(row[7]) for row in requests)
    }


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('jar')
    for label, number in count(parser.parse_args().jar).items():
        print(f'{label}  {number:,}')
