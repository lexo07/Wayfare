"""Each line ends a particular conversation. The optional food reply is separate."""
def endings(lang,groups):
    def add(prefix,keys,values):
        for k,s in zip(keys,values.split('|'),strict=True):
            assert s and len(s)<=122 and prefix+k not in lang,(prefix,k,s)
            lang[prefix+k]=s
    kinds=groups('goodbyes.txt')
    assert set(kinds)==set(groups('moments.txt'))
    for kind,(personal,regular) in kinds.items():
        add('wayfare.visit.'+kind+'.',['shared'+str(i) for i in range(1,6)],personal)
        add('wayfare.visit.'+kind+'.',['return'+str(i) for i in range(3)],regular)
    add('wayfare.visit.cat.',['other'+str(i) for i in range(1,6)],
        "Thanks for lunch. If I lean this way, could you get the other ear too?|That was delicious. Just a minute longer on your lap, then I'll go.|Thanks. Next time I'll close my eyes first, and you do the nose part.|Thank you. I'd better get up before I fall asleep on you again.|Thank you. Hear that purr? It means I'd like you to stay.")
    social=groups('partings.txt')
    assert set(social)==set(groups('road.txt'))
    sendoffs=groups('farewell.txt')
    assert set(sendoffs)==set(social)|set(kinds)
    for role,lines in sendoffs.items():
        names=('first0 first1 friend0 friend1 favorite hurt peace slow late'
               if role in social else 'visit0 visit1').split()
        for phase,row in zip(names,lines,strict=True):
            choice,reply=row.split('|')
            assert len(choice)<=42 and '%' not in row and row.strip()==row,(role,phase,row)
            add(f'wayfare.farewell.{role}.{phase}.',['choice','answer'],row)
    for mood,(line,reminder,generic) in social.items():
        add('wayfare.parting.'+mood+'.','quiet peace invite host guest swap chat usual again'.split(),line)
        lang['wayfare.again.'+mood]=reminder
        add('wayfare.taste.'+mood+'.','012',generic)
    for dish,lines in groups('tastes.txt').items():
        add('wayfare.taste.'+dish+'.','012',lines[0])
    # A nearby murmur and a different reply when the cook checks in.
    patience={
        "rude": (
            "How long does one order take?|Any chance I'll eat today?",
            "I've waited long enough.|I'm hungry enough to try my luck elsewhere.",
            "You know how I get when I'm hungry.|You're lucky I like your cooking this much.",
            "I'd have left by now if it were anyone else.|Come on, old friend. I'm starving here."),
        "grand": (
            "Might I ask how much longer?|I do hope my turn is coming soon.",
            "I'm afraid I can spare very little time now.|I shall have to take my leave shortly.",
            "Shall I keep you company while you finish?|A good meal takes time, my dear. How goes it?",
            "Duty calls, old friend. Is my meal nearly ready?|I fear I've lingered too long, even for your cooking."),
        "dry": (
            "My stomach has a few questions.|I hope that rumbling was thunder.",
            "At this rate I might as well order my next meal too.|I may have to eat on the road after all.",
            "You know me. Patient until I smell food.|I came for the company. My stomach disagrees.",
            "I like a long visit as much as you do. Still hungry, though.|I'd stay longer, but I've already said that twice."),
        "curious": (
            "How close is it to being ready?|Can I have a peek at how it's coming along?",
            "Did I miss you calling for me?|Is there still time to eat before I go?",
            "Can I help you finish up?|Would you show me how you make it while I wait?",
            "Could I take it with me for the road?|I wish I could stay longer. Is it nearly ready?"),
        "shy": (
            "Um, is it nearly ready?|Sorry to bother you. Am I still in line?",
            "I think I'll have to go soon.|I hope you heard me earlier. I do speak rather softly.",
            "I can stay a bit longer if you need me to.|It's nice here with you. How's the food coming?",
            "I hate to rush you, but I should be going soon.|I meant to leave a while ago. I wanted to wait for you."),
        "neighborly": (
            "Need a hand with anything?|How's it coming along over there?",
            "I'd best be on my way soon. Nearly ready?|I've got a ways to go yet. Can I eat before I head out?",
            "I've got time for another story if you have.|Go on, let me help with the last bit.",
            "I'd love to stay all day, but I ought to get going.|I'll give it a little longer for you, friend.")
    }
    assert set(patience)==set(groups('road.txt'))
    for mood,lines in patience.items():
        for phase,pair in zip(('guest.slow','guest.late','close.slow','close.late'),lines,strict=True):
            add(f'wayfare.patience.{mood}.{phase}.','01',pair)
    add('wayfare.slow.','012345',
        "Thanks. I was getting pretty hungry out here.|"
        "Ah, there you are. I was just about to ask how it was coming along.|"
        "Thank you. I had time for a little nap while I waited.|"
        "That took a while. I'm glad I stayed for it.|"
        "Thanks for the meal. I'll have to hurry back now.|"
        "I could smell it cooking for ages. Thanks for bringing it out.")
    add('wayfare.late.','012345',
        "I thought you'd forgotten about me.|"
        "I was just about to leave. A little word next time would help.|"
        "I wish I'd known it'd take that long. I could've come back later.|"
        "Thank you. I'm afraid I'm running late now.|"
        "I don't mind waiting a bit, but that was a long time.|"
        "I nearly gave up on supper. I'd better get going.")
    lang.update({'wayfare.favoriteCat':"I used to come here for the food. Now I mostly come to see you. You're my favorite.",
        'wayfare.bye.wait':"Sorry to keep you waiting. Safe travels.",
        'wayfare.taste.late':"It was good. I just wish I'd had more time to enjoy it.",
        'wayfare.taste.quiet':"The food was fine. I think I'll head home now.",
        'wayfare.shortThanks':"Thanks for the food. I should get going.",
        'wayfare.referralThanks':"Now I know why %s talks about this place so much. Thanks for having me.",
        'wayfare.partyThanks':"Thanks for making room for all of us. I'm glad we came together.",
        'wayfare.nextThanks':"Thanks. I'll ask around on my way home.",
        'wayfare.bye.short':"Take care.",'wayfare.bye.pet':"There you go.",
        'wayfare.bye.favorite':"I'm glad we're friends, %s.",'wayfare.bye.group':"Come back anytime, all of you.",
        'wayfare.bye.invite':"I'll save you some room.",'wayfare.bye.first':"Come back anytime, %s."})
    add('wayfare.bye.bye','01234',"See you soon, %s.|It's always good to see you.|Safe trip home.|See you next time, %s.|I'm glad you came by.")
