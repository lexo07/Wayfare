"""Lines for listening, returning with a friend, and quiet company."""


def compile_company(root, groups, moods, lang):
    def add(key, value, limit=118, placeholders=0):
        key = 'wayfare.' + key
        assert key not in lang and value and len(value) <= limit, (key,value)
        assert value == value.strip() and value.count('%s') == placeholders, (key,value)
        lang[key] = value

    add('newNote','%s left a note on your Order Ticket.',placeholders=1)
    add('noteFrom','On the back')
    add('taste.leftovers',"I was going to ask you to wrap up half for later. You may have noticed there's been a change of plan.")
    add('mealLabel','Remember the %s?',placeholders=1)
    add('defaultTopic',"How's it going?")
    add('broughtYou',"What brings you here?")
    for mood, lines in {
        'neighborly':["Would you mind making %s?", "I'd love the %s.", "How about %s today?", "Any chance of %s?"],
        'shy':["Could I try the %s?", "Um, %s for me, please.", "Is there time for %s?", "I'd like the %s, if that's okay."],
        'grand':["May I have the %s?", "The %s, please.", "I'd be delighted to try your %s.", "I believe I'll have the %s."],
        'rude':["%s. Please.", "You still making %s?", "I'd go for the %s.", "I could really use some %s."],
        'curious':["Could I try your %s?", "What's in the %s? I'd like some.", "How about the %s?", "Can I see how you make %s?"],
        'dry':["I'll have the %s.", "One order of %s, please.", "Put me down for %s.", "I think it's time for %s."]
    }.items():
        for i, line in enumerate(lines):
            add(f'simple.{mood}.{i}', line, 58, 1)
    add('catHomecoming',"I used to practice what I'd say on the way over. Now I just hurry. Could I have %s?", placeholders=1)
    add('longWay',"I went the long way round. It was lovely. I won't be doing it again.")
    add('pieOffer',"I'm out of pumpkin soup. How about pie?")
    add('pieYes',"I came all this way for soup. Hang on, what kind of pie? Oh. Yeah, I'll have that.")
    add('pieNo',"I came all this way for soup. Think I'll hold out for it, thanks.")
    for mood, wait in zip(moods, [
        "Go on, I'll stay here. If anyone asks, I'll tell them you're busy.",
        "Could I sit over here? I like hearing you cook.",
        "Very well. I'll keep watch. I take that quite seriously.",
        "Fine. I'm taking the good spot, though.",
        "Can I watch? I want to see which part smells so good.",
        "Lucky for you, I've got a nap I've been putting off."], strict=True):
        add('wolfWait.'+mood,wait)
    for voice, slow, last in [
        ('neighborly',"I've done that. Is there anything you can leave out to save time?","I can stay for a minute or two. How's it coming?"),
        ('shy',"Are you still working on it? I don't mind waiting a bit longer.","I do need to go soon. I'm sorry. I really wanted to stay."),
        ('grand',"I appreciate you telling me. You may have to excuse my stomach.","I can give you a little longer. I'm afraid that's all the time I have."),
        ('rude',"I thought so too. How much longer?","If it's almost ready, I'll wait. If it isn't, tell me now."),
        ('curious',"What part takes the longest? I always think it'll be the chopping.","I'm going to have to go soon. Is it nearly done?"),
        ('dry',"Good thing I brought enough hunger for both of us.","I'm running out of time. And of things to do with it."),
        ('bread',"I know that feeling. I once told a whole village the bread would be ready in ten minutes.","I can stay a little longer. How's it coming?")]:
        add('late.'+voice+'.slow',slow)
        add('late.'+voice+'.last',last)
    add('company.frogReturn',"I kept thinking of things to tell you. Now you're here and I can't remember a single one.")
    add('company.frog',"Oh, you remember him! He's got a little one now. It can already jump farther than I can.")
    feelings='worn good miss worry small'.split()
    asides = groups('asides.txt')
    assert set(asides) == set(moods)
    for mood in moods:
        for group, row in zip(['new','friend'],asides[mood],strict=True):
            pool = row.split('|')
            assert len(set(pool)) == len(pool) == 6
            for i, text in enumerate(pool):
                add(f'aside.{mood}.{group}.{i}', text, 60)
    events=set('near again pet away close hello return hurt sorry quiet welcome meal request home listen'.split()+feelings)
    for mood in moods:
        seen=set()
        for line in (root/'voices'/f'{mood}.txt').read_text('utf8').strip().splitlines():
            if not line: continue
            key,*options=line.split('|')
            assert key not in seen, (mood,key)
            seen.add(key)
            if key=='rest':
                add(f'parting.{mood}.rest',*options)
            elif key.startswith('check.'):
                for field,text in zip(['check','answer1','answer2'],options,strict=True):
                    add(f'{key}.{mood}.{field}',text)
            else:
                assert len(set(options))==len(options)==3,(mood,key)
                for i,text in enumerate(options):
                    if key.startswith('note.'):
                        add('note.'+mood+'.'+key[5:]+f'.{i}',text,104)
                    else:
                        add(f'company.{mood}.{key}.{i}',text,118,int(key=='request'))
        required = events|{'rest','note.quiet','note.favorite','note.visit'}|{f'check.{f}' for f in feelings}
        assert seen==required,(mood,seen^required)
    for f, a, b in [
        ('worn',"A little better, thanks.","Still pretty tired."),
        ('good',"It's still making me smile.","Today's been harder."),
        ('miss',"I'd like to talk about them.","I'd rather sit with you."),
        ('worry',"I gave it a try.","I haven't tried yet."),
        ('small',"I think I needed the rest.","I still feel a little stuck.")]:
        add(f'check.{f}.cook.check1',a,42)
        add(f'check.{f}.cook.check2',b,42)
    arcs=groups('friends.txt')
    assert set(arcs)=={str(i) for i in range(12)}
    for index,stages in arcs.items():
        assert len(stages)==3, index
        for stage,row in enumerate(stages):
            for part,text in zip(['topic','a','b','question','reply'],row.split('|'),strict=True):
                add(f'friends.{index}.{stage}.{part}',text,42 if part in ('topic','question') else 118,
                    1 if part in ('topic','a','b') else 0)
