"""Validate complete exchanges, including the two possible callbacks on a later visit."""
def conversations(lang,groups,moods):
    orders = groups('orders.txt')
    assert set(orders) == set(moods)
    for mood, rows in orders.items():
        assert len(rows) == 7, mood
        for rank, row in enumerate(rows):
            versions = row.split('|')
            assert len(set(versions)) == len(versions) == 5, (mood,rank)
            for i, text in enumerate(versions):
                assert text.count('%s') == 1 and len(text) <= 100, (mood,rank,text)
                lang[f'wayfare.request.{mood}.{rank}.{i}'] = text
    speakers = set(groups('stories.txt'))
    idle = groups('waiting.txt')
    assert set(idle) == speakers
    for speaker, (row,) in idle.items():
        lines = row.split('|')
        assert len(lines) == len(set(lines)) == 3 and all(0 < len(s) < 64 for s in lines)
        for i, text in enumerate(lines):
            lang[f'wayfare.waiting.{speaker}.{i}'] = text
    deck = groups('tabletalk.txt')
    assert set(deck) == speakers | set(moods)
    for speaker, lines in deck.items():
        count = 6 if speaker in moods else 4
        assert len(lines) == 4 * count, (speaker,len(lines))
        for index in range(count):
            first, a, b, rude = lines[index*4:index*4+4]
            key = f'wayfare.talk.{speaker}.{index}.'
            def write(names,row,branch=''):
                for name, text in zip(names.split(),row.split('|'),strict=True):
                    assert text and text.strip() == text and '%' not in text, (key,text)
                    assert len(text) <= (42 if name in ('topic','choice','followup','later') else 125), (key,text)
                    lang[key+name+branch]=text
            write('topic chat',first)
            for num,row in enumerate((a,b),1):
                write('choice reply followup ending later return',row,str(num))
            write('choice reply',rude.removeprefix('!'),'3')
