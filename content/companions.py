"""Each speaker has a distinct account and answer. Only the last two lines play in the world."""
from collections import Counter
from itertools import combinations_with_replacement

def compile_pairs(groups, moods, lang):
    voices = Counter()
    index = {}
    starts = set()
    outings = groups('friends.txt')
    assert set(outings) == {str(i) for i in range(12)}
    for head, rows in groups('together.txt').items():
        story, a, b, bond = head.split()
        assert bond in {'friend','rival'} and a in moods and b in moods, head
        assert int(story) >= 12 and story not in index and len(rows)==3, head
        voices[tuple(sorted((a,b)))] += 1
        index[story] = head
        outings[story] = rows
    for story, rows in outings.items():
        assert len(rows) == 3, story
        for stage, row in enumerate(rows):
            fields = row.split('|')
            assert len(fields) == 9 and fields[1] != fields[2] and fields[3] != fields[4] and fields[5] != fields[6], (story, row)
            assert fields[0] not in starts, fields[0]
            starts.add(fields[0])
            for name, line, size in zip('topic a b questiona questionb replya replyb call listen'.split(), fields,
                    (45,119,119,42,42,112,112,62,62),strict=True):
                assert line and line.strip()==line and len(line)<=size, (story,name,len(line),line)
                assert '%' not in line.replace('%s','') and (name!='topic' or '%s' in line), (story,line)
                lang[f'wayfare.friends.{story}.{stage}.{name}']=line
    apart = groups('apart.txt')
    assert set(apart) == set(outings)
    questions = set()
    for story, rows in apart.items():
        assert len(rows) == 3, story
        for stage, row in enumerate(rows):
            for side, line in zip('ab', row.split('|'), strict=True):
                assert 0 < len(line) <= 115 and line.strip()==line and line.count('%s')==1, (story,stage,line)
                assert line not in questions, (story,stage,line)
                questions.add(line)
                lang[f'wayfare.friends.{story}.{stage}.apart{side}'] = line
    for pair in combinations_with_replacement(sorted(moods),2):
        assert voices[pair]>=2,(pair,voices[pair])
    news = groups('news.txt')
    assert set(news)==set(moods)
    lang['wayfare.news.greeting'] = '%s asked me to say hi.'
    for voice, rows in news.items():
        assert len({row.split('|')[0] for row in rows}) == 6
        assert voice in moods and len(rows)==6
        for row in rows:
            event,*lines=row.split('|')
            assert event in {'ask','friend','rival','seen','hello','passed'} and len(set(lines))==len(lines)==3
            for i,text in enumerate(lines):
                assert 0 < len(text) <= (42 if event=='ask' else 112) and ('%s' in text or event!='ask'),text
                lang[f'wayfare.news.{voice}.{event}.{i}']=text
    return ('\n'.join(index.values())+'\n').encode('utf8')
