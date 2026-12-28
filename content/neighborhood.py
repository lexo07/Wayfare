"""A question, two possible paths and two later visits for each path."""
def neighborhood_stories(lang, groups, jobs, voices):
    roles = groups('neighborhood.txt')
    assert set(roles) == jobs | {'young'} | {'watch.' + v for v in voices}
    seen = set()
    def line(key, text, limit=116):
        assert 0 < len(text) <= limit and text.strip() == text and '%' not in text, (key, text)
        key = 'wayfare.neighbor.' + key
        assert key not in lang
        lang[key] = text
    for role, rows in roles.items():
        assert len(rows) == (3 if role.startswith('watch.') else 6), (role, len(rows))
        for index, row in enumerate(rows):
            root = f'street.{role}.{index}.'
            question, *parts = row.split('|')
            assert len(parts) == 12 and question not in seen, (root, row)
            seen.add(question)
            line(root + 'question', question)
            for i in (1, 2):
                choice, reply, follow, update, ask, end = parts[6*(i-1):6*i]
                line(root + f'choice{i}', choice, 42)
                line(root + f'reply{i}', reply)
                key = root + f'then{i}'
                line(key + '.follow', follow, 42)
                line(key, update)
                line(key + '.ask', ask, 42)
                line(key + '.end', end)
    for i, (ask, end) in enumerate([
        ("Does the cat like her cushion?", "Loves it. I made myself one, too. She sleeps across both."),
        ("How's First Mate Puddle?", "She's captain now. She took my seat. I just row."),
        ("Is that cat still sailing with you?", "Every morning. Yesterday I stayed home and she came to the door to get me.")
    ], 1):
        line(f'fisherman.then{i}.ask', ask, 42)
        line(f'fisherman.then{i}.end', end)
