"""Check the dialogue tables as we compile them into the language pack."""
def friendships(lang,groups):
    def rows(values,keys,prefix):
        for key,text in zip(keys.split(),values,strict=True):
            assert text.strip() and prefix+key not in lang,(prefix,key)
            lang[prefix+key]=text
    lang['wayfare.order.revised']='Changed order · '
    lang['wayfare.order.confirmed']='Current order · '
    # Finish remembered visits from older saves before offering the new stories.
    for key,line in {
        'zombie1':"How's Dot doing?|She's settled into the wider cuff. There's room for her web now.|She moved to the other sleeve. I check for her before I put my coat on.",
        'skeleton1':"How's the nest?|I kept it for spring. The wren has been back to look it over.|The daisy took root. It even has a little bud now.",
        'skeleton2':"How did the knitting go?|The scarf keeps the wind out nicely.|The hat was tiny, but the wren still wouldn't wear it.",
        'creeper2':"How did the cake turn out?|Everyone loved the fresh berries.|The smile came out a little crooked. My friend loved it."
    }.items():rows(line.split('|'),'later later1 later2',f'wayfare.prior.{key}.')
    kinds=set(groups('stories.txt'))
    moments=groups('moments.txt')
    voices=groups('visits.txt')
    assert kinds==set(moments)==set(voices)==set(groups('chats.txt'))
    for kind in sorted(kinds):
        assert len(moments[kind])==5,kind
        for index,scene in enumerate(moments[kind],1):
            rows(scene.split('|'),'label prompt pick1 answer1 pick2 answer2 later later1 later2',
                 f'wayfare.moment.{kind}.{index}.')
        greetings,thanks,ordinary=voices[kind]
        assert all(t.count('%s')==1 for t in greetings.split('|')),kind
        prefix=f'wayfare.visit.{kind}.'
        rows(greetings.split('|'),'hello0 hello1 hello2 hello3 hello4 hello5 hello6 usual remind',prefix)
        rows(thanks.split('|'),'firstThanks thanks word dearest invite',prefix)
        rows(ordinary.split('|'),'call wait follow stay happy missing no timeout',prefix)
    for kind,order,thanks in [
        ('cat',"Did you save me a bite? I'd love some %s.","Hear that purr? That's my way of saying thank you."),
        ('wolf',"I heard your bag rustle. Is there any %s in there for me?",'You have a bit on your thumb. There! All clean.'),
        ('pet',"I saved your place beside me. Did you bring %s?",'That was lovely. Can we sit here a little longer?')]:
        rows([order,thanks],'home petThanks',f'wayfare.visit.{kind}.')
    # Returning guests can finish the story they actually had in an older save.
    for scene,line in {
        "wolf4":"Did you get some rest?|I did. In my dream I could hear two little drums.|I tried to settle down the same way. It's easier with you beside me.",
        "villager4":"Kept up our tradition?|Yes. My good news for today is that I found you again.|I was hoping we could sit quietly together again.",
        "traveler5":"How's our promise going?|I asked for help on the road yesterday. Someone walked with me the whole way.|I'm happy to see you. It's getting easier to say.",
        "shared4":"Felt that way again?|I felt that little flutter when I saw you.|I hurried the last few steps again. Couldn't help it.",
        "shared7":"Ready to count to three?|I still can't get past two without smiling.|Only if you promise to make that face again.",
        "shared13":"Got a moment to listen?|Of course. I've always got time to hear what's on your mind.|Come a little closer. I've got a whispered hello for you.",
        "shared14":"Anything to celebrate?|We found each other again. That's a good enough reason for me.|It's been a long day, but here we are.",
        "shared16":"Did you like our goodbye?|I did. You said until next time, and here we are.|I dreamed we met on the road. You were early.",
        "shared18":"Had time to rest?|I stopped and took that deep breath we talked about. It helped.|I took a nap for both of us.",
        "shared19":"Another kind word for me?|You give me time to find the right words. I like that.|You have excellent taste in friends.",
        "shared21":"How did that greeting go?|Someone said hello back. We talked for ages.|I stood tall and used a much smaller voice this time.",
        "shared23":"Anything else we share?|We both know how to make the other one smile.|We both came back for another chat."
    }.items():rows(line.split('|'),'later later1 later2',f'wayfare.earlier.{scene}.')
    stages=['What brings you here?', 'How was the trip back?', 'Any news from the road?', 'How have you been?', 'Anything on your mind?', "What's on your mind, old friend?", "Got a story for me, old friend?"]
    calls=['Hello there!', 'It’s me, %s!', 'Back for another helping!', 'There’s my friend!', 'I saved you a story!', 'Guess who missed you!', "There's my favorite cook!"]
    for i,(topic,call) in enumerate(zip(stages,calls,strict=True)):
        lang[f'wayfare.topic.{i}']=topic
        lang[f'wayfare.arrive.{i}']=call
    lang.update({'wayfare.sentby.call':'%s sent me!', 'wayfare.brought.2':'I brought %s! I’ve been telling them about your cooking. I’ll have %s.',
                 'wayfare.brought.3':'I told %s about you, and we picked up another friend on the way. I’ll have %s, please.'})
    roads=groups('road.txt')
    assert len(roads)==6
    for mood,(catchup,welcome,solo,together) in roads.items():
        rows(catchup.split('|'),'1 2 3 4 5 6',f'wayfare.catchup.{mood}.')
        rows(welcome.split('|'),'5 6',f'wayfare.welcome.{mood}.')
        assert solo.count('%s')==together.count('%s')==2
        lang['wayfare.sentby.solo.'+mood]=solo
        lang['wayfare.sentby.together.'+mood]=together
