# Source material for the optional branches of the native RPG Dialogue conversations.
def pages(lang,groups,dialogue,put,d,tr,value,answer,branch,root):
    def option(field,action):
        o=answer(tr('say'),action)
        o['with']=[value(field)]
        return o
    give=answer(tr('give'),'give')
    give['with']=[value('dish')]
    accept=answer("I'll get it ready.",'accept')
    refuse=answer('No, thank you.','refuse')
    sorry=answer("I'm sorry, I can't make that today.",'sorry')
    back=branch('About your order…','order')
    visit=branch('Follow, wait or change order…','directions')
    pay=branch('What can you offer?','pay')
    story=branch(tr('say'),'story')
    story['with']=[value('topic')]
    def bond(label,action,minimum):
        entry=option('label',action) if label is None else answer(label,action)
        entry['requires']=[dict(condition='wayfare:bond',minimum=minimum)]
        return entry
    moment=bond(None,'moment',3)
    invite=bond('Bring a friend next time?', 'invite',5)
    trade=option('trade','bargain')
    chat=option('chatLabel','chat')
    dialogue('order','order',[give,accept,story,moment,pay,visit,sorry,refuse])
    dialogue('moment','prompt',[option('pick1','pick1'),option('pick2','pick2'),back])
    dialogue('shared','answer',[invite,back,give,accept,visit])
    dialogue('invited','invite',[back,give,accept,visit])
    dialogue('directions','directions',[answer('Follow me.','follow'),answer('Wait right here.','stay'),trade,back,sorry])
    dialogue('story','story',[chat,moment,invite,back,pay,visit,give])
    dialogue('chat','chat',[option('choice1','warm'),option('choice2','joke'),option('choice3','brusque'),back])
    dialogue('reaction','reply',[back,pay,give,accept,visit,sorry])
    dialogue('hurt','reply',[answer("I'm sorry. That was unkind.",'apology'),back,pay,accept,give,sorry])
    dialogue('pay','pay',[back,give,accept,visit,sorry])
    goodbye={'label':tr('say'),'with':[value('goodbye')]}
    dialogue('thanks','thanks',[goodbye,branch('How was the food?','taste')])
    dialogue('taste','taste',[goodbye])
    dialogue('missing','missing',[back,accept,trade,sorry,refuse])
    put(d+'dialogue_choices/kitchen',{'into':['rpg_villagers:business'],'priority':-10,'choices':[branch("Any news from the village?",'village')]})
    other=branch("What else have you heard?",'village')
    done=dict(label='See you around.')
    dialogue('village','village',[option('topic','localchat'),other,dict(label='Back to our conversation.',actions=[dict(type='rpg_dialogue:go_back')]),done])
    dialogue('neighbor','question',[option('choice'+str(i),'local'+str(i)) for i in range(1,4)]+[other])
    dialogue('localreply','reply',[other,done])
    dialogue('followup','then',[other,done])
    for kind,tales in groups('chats.txt').items():
        assert len(tales)==5
        for i,episode in enumerate(tales):
            fields=['chat','choice1','reply1','choice2','reply2','choice3','reply3']
            for k,line in zip(fields,episode.split('|'),strict=True):lang[f'wayfare.chat.{kind}.{i}.{k}']=line
    for job,episode in groups('neighbors.txt').items():
        fields=['question']+[f'{what}{i}' for i in range(1,4) for what in ('choice','reply','then')]
        for k,line in zip(fields,episode[0].split('|'),strict=True):lang[f'wayfare.neighbor.{job}.{k}']=line
    feelings=iter(line for line in (root/'feelings.txt').read_text(encoding='utf8').splitlines() if line.strip())
    reactions=dict(zip(feelings,feelings,strict=True))
    assert len(reactions)==14
    for key,record in reactions.items():
        for mood,line in zip(['neighborly','shy','grand','rude','curious','dry'],record.split('|'),strict=True):
            for i in range(3):lang[f'wayfare.{mood}.{key}.{i}']=line
    for kind,line in {
        'wolf':"I brought this back from the hunt. Want to trade?",
        'cat':"I picked this out for you. Will it do?",
        'fox':"I dug this up from my winter stash. I remembered the spot this time!",
        'zombie':"Found this on the road. I even brushed the dirt off for you.",
        'skeleton':"I shook out my quiver. There's a little more in there than I thought.",
        'creeper':"I found this down in the caves. Here, you can keep it.",
        'villager':"This is what I put aside at the market this morning.",
        'pig':"A little something from my last dig around the garden.",
        'cow':"I brought you something from the farm in exchange.",
        'rabbit':"I tucked these treasures away under the garden gate.",
        'sheep':"A fair trade from our little hillside flock.",
        'chicken':"I've been collecting things in a corner of the coop."
    }.items():lang['wayfare.gift.'+kind]=line
    lang.update({'wayfare.cuddle.cat':"I'll save you a spot in the sun.",'wayfare.cuddle.wolf':"I'll bring my stick. Can we play after we eat?",'wayfare.cuddle.pet':"Stay with me a little longer?"})
