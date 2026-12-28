/* 朝夕镇 · 生成式居民引擎（Web / 跨端版）
   参照 Stanford generative_agents / Smallville：记忆流 → 检索 → 反思 → 日程规划。
   与 Android 版 TownAgents.kt 同一套数据、规则与持久化格式（ZTA1 行格式），完全离线运行。 */
(function(root){
'use strict';

const SPOTS=[
  {id:'workshop',zh:'木工坊',en:'Carpentry',x:56,y:141,topic:'craft'},
  {id:'kiln',zh:'陶窑',en:'Kiln',x:136,y:141,topic:'craft'},
  {id:'weaving',zh:'织造坊',en:'Weaving Mill',x:216,y:141,topic:'craft'},
  {id:'shop',zh:'巧工阁',en:'Gadget Shop',x:296,y:141,topic:'craft'},
  {id:'star',zh:'星象台',en:'Observatory',x:376,y:141,topic:'stars'},
  {id:'library',zh:'图书馆',en:'Library',x:488,y:141,topic:'books'},
  {id:'cafe',zh:'咖啡馆',en:'Café',x:96,y:280,topic:'food'},
  {id:'canteen',zh:'食堂',en:'Canteen',x:244,y:280,topic:'food'},
  {id:'dorm',zh:'宿舍',en:'Dorm',x:540,y:280,topic:'dorm'},
  {id:'plaza',zh:'广场',en:'Plaza',x:322,y:214,topic:'plaza'},
  {id:'pond',zh:'池塘',en:'Pond',x:178,y:248,topic:'pond'}
];
const spotOf=id=>SPOTS.find(s=>s.id===id)||SPOTS[SPOTS.length-1];
const locName=(id,en)=>{const s=spotOf(id);return en?s.en:s.zh;};
const ITEMS=[
  // 采集 / 钓获 / 礼物
  {id:'flower',zh:'小野花',en:'Wildflower',glyph:'🌼'},
  {id:'fish_carp',zh:'鲫鱼',en:'Crucian carp',glyph:'🐟'},
  {id:'fish_koi',zh:'锦鲤',en:'Koi',glyph:'🎏'},
  {id:'old_boot',zh:'旧靴子',en:'Old boot',glyph:'🥾'},
  {id:'star_sand',zh:'星砂',en:'Star sand',glyph:'✨'},
  {id:'book_note',zh:'读书笔记',en:'Reading notes',glyph:'📖'},
  {id:'veggie',zh:'时蔬',en:'Fresh vegetables',glyph:'🥬'},
  // 工坊材料（可拿取，可卖工分）
  {id:'wood_scrap',zh:'边角木料',en:'Wood offcut',glyph:'🪵'},
  {id:'clay_lump',zh:'陶土',en:'Clay lump',glyph:'🧱'},
  {id:'yarn',zh:'线团',en:'Ball of yarn',glyph:'🧶'},
  {id:'gear',zh:'小齿轮',en:'Small gear',glyph:'⚙️'},
  // 食材（菜摊 / 粮肉铺 / 菜畦 / 树下）
  {id:'tomato',zh:'番茄',en:'Tomato',glyph:'🍅'},
  {id:'egg',zh:'鸡蛋',en:'Egg',glyph:'🥚'},
  {id:'greens',zh:'青菜',en:'Greens',glyph:'🥬'},
  {id:'rice',zh:'米饭',en:'Bowl of rice',glyph:'🍚'},
  {id:'noodle',zh:'面条',en:'Noodles',glyph:'🍜'},
  {id:'chicken',zh:'鸡腿',en:'Chicken leg',glyph:'🍗'},
  {id:'pork',zh:'五花肉',en:'Pork belly',glyph:'🥓'},
  {id:'potato',zh:'土豆',en:'Potato',glyph:'🥔'},
  {id:'carrot',zh:'胡萝卜',en:'Carrot',glyph:'🥕'},
  {id:'mushroom',zh:'香菇',en:'Shiitake',glyph:'🍄'},
  {id:'tofu',zh:'豆腐',en:'Tofu',glyph:'🧊'},
  {id:'seaweed',zh:'紫菜',en:'Seaweed',glyph:'🌿'},
  // 饮品
  {id:'coffee_cup',zh:'外带咖啡',en:'Takeaway coffee',glyph:'☕'},
  {id:'americano',zh:'美式咖啡',en:'Americano',glyph:'☕'},
  {id:'latte',zh:'拿铁',en:'Latte',glyph:'🥛'},
  {id:'mocha',zh:'摩卡',en:'Mocha',glyph:'🍫'},
  {id:'cocoa',zh:'热可可',en:'Hot cocoa',glyph:'🍫'},
  // 成品菜
  {id:'tomato_egg',zh:'番茄炒蛋',en:'Tomato & egg',glyph:'🍳'},
  {id:'tomato_egg_rice',zh:'番茄炒蛋盖饭',en:'Tomato-egg rice bowl',glyph:'🍛'},
  {id:'chicken_rice',zh:'红烧鸡腿饭',en:'Braised chicken rice',glyph:'🍗'},
  {id:'noodle_soup',zh:'阳春面',en:'Plain noodle soup',glyph:'🍜'},
  {id:'seaweed_soup',zh:'紫菜蛋花汤',en:'Seaweed egg-drop soup',glyph:'🥣'},
  {id:'egg_fried_rice',zh:'蛋炒饭',en:'Egg fried rice',glyph:'🍚'},
  {id:'pork_rice',zh:'红烧肉盖饭',en:'Braised pork rice',glyph:'🍱'},
  {id:'mushroom_tofu',zh:'香菇豆腐汤',en:'Mushroom tofu soup',glyph:'🍲'},
  {id:'veggie_stir',zh:'清炒时蔬',en:'Stir-fried greens',glyph:'🥬'},
  {id:'fish_soup',zh:'鲫鱼汤',en:'Crucian carp soup',glyph:'🍲'},
  {id:'home_cooked',zh:'家常菜',en:'Home-style dish',glyph:'🥘'},
  {id:'fish_bleak',zh:'白条鱼',en:'Silver bleak',glyph:'🐟'},
  {id:'fish_bream',zh:'鳊鱼',en:'Bream',glyph:'🐠'},
  {id:'fish_tilapia',zh:'罗非鱼',en:'Tilapia',glyph:'🐠'},
  {id:'fish_bitterling',zh:'鳑鲏鱼',en:'Bitterling',glyph:'🐟'},
  {id:'fish_grass',zh:'草鱼',en:'Grass carp',glyph:'🐟'},
  {id:'fish_bass',zh:'鲈鱼',en:'Perch',glyph:'🐟'},
  {id:'fish_mandarin',zh:'鳜鱼',en:'Mandarin fish',glyph:'🐠'},
  {id:'fish_trout',zh:'虹鳟',en:'Rainbow trout',glyph:'🐟'},
  {id:'fish_blackcarp',zh:'青鱼',en:'Black carp',glyph:'🐟'},
  {id:'fish_redcarp',zh:'红鲤',en:'Red carp',glyph:'🎏'},
  {id:'fish_salmon',zh:'镜湖银鲑',en:'Mirror salmon',glyph:'🐟'},
  {id:'fish_pompano',zh:'金鲳鱼',en:'Golden pompano',glyph:'🐠'},
  {id:'fish_star_koi',zh:'星辉龙鲤',en:'Starlit dragon koi',glyph:'🐉'},
  {id:'fish_moon_sturgeon',zh:'月白巨鲟',en:'Moonlit sturgeon',glyph:'🐋'},
  {id:'fish_golden_arowana',zh:'金辉龙鱼',en:'Golden arowana',glyph:'🌟'}
];
// 回收价（工分）：成品菜最值钱，材料次之，食材最低
const PRICES={fish_carp:8,fish_koi:18,old_boot:2,star_sand:6,flower:3,book_note:4,coffee_cup:5,veggie:4,
  wood_scrap:2,clay_lump:2,yarn:2,gear:3,
  tomato:2,egg:1,greens:2,rice:2,noodle:3,chicken:4,pork:5,potato:2,carrot:2,mushroom:3,tofu:2,seaweed:2,
  americano:6,latte:7,mocha:7,cocoa:6,
  tomato_egg:10,tomato_egg_rice:13,chicken_rice:16,noodle_soup:10,seaweed_soup:8,egg_fried_rice:11,pork_rice:18,mushroom_tofu:10,veggie_stir:8,fish_soup:14,home_cooked:12,
  fish_bleak:6,fish_bream:10,fish_tilapia:9,fish_bitterling:7,fish_grass:15,fish_bass:18,fish_mandarin:22,fish_trout:20,fish_blackcarp:17,fish_redcarp:32,fish_salmon:40,fish_pompano:42,fish_star_koi:88,fish_moon_sturgeon:108,fish_golden_arowana:118}
// 灶台菜谱：需要背包里的食材（做好的菜进背包，可以吃、卖或送人）
const RECIPES=[
  {id:'tomato_egg',need:[['tomato',1],['egg',2]],cost:0,zh:'番茄炒蛋',en:'Tomato & egg',glyph:'🍳',zhDesc:'番茄炒出沙，鸡蛋滑嫩，拌饭最香',enDesc:'Tomato cooked down, eggs still soft'},
  {id:'noodle_soup',need:[['noodle',1],['greens',1]],cost:0,zh:'阳春面',en:'Plain noodle soup',glyph:'🍜',zhDesc:'一勺猪油一撮葱花，汤清面弹',enDesc:'Clear broth, springy noodles'},
  {id:'seaweed_soup',need:[['seaweed',1],['egg',1]],cost:0,zh:'紫菜蛋花汤',en:'Seaweed egg-drop soup',glyph:'🥣',zhDesc:'紫菜一撕，蛋液一淋，汤花就开了',enDesc:'Seaweed torn, egg drizzled — ribbons bloom'},
  {id:'egg_fried_rice',need:[['rice',1],['egg',1],['carrot',1]],cost:0,zh:'蛋炒饭',en:'Egg fried rice',glyph:'🍚',zhDesc:'隔夜饭粒粒分明，锅气十足',enDesc:'Day-old rice, one smoky wok'},
  {id:'chicken_rice',need:[['chicken',1],['rice',1]],cost:0,zh:'红烧鸡腿饭',en:'Braised chicken rice',glyph:'🍗',zhDesc:'鸡腿收汁浇在饭上，油亮亮的一份',enDesc:'Glossy chicken leg over rice'},
  {id:'pork_rice',need:[['pork',1],['rice',1],['potato',1]],cost:0,zh:'红烧肉盖饭',en:'Braised pork rice',glyph:'🍱',zhDesc:'五花肉炖到入口即化，土豆吸满汤汁',enDesc:'Melt-in-mouth pork belly with soaked potato'},
  {id:'mushroom_tofu',need:[['mushroom',1],['tofu',1]],cost:0,zh:'香菇豆腐汤',en:'Mushroom tofu soup',glyph:'🍲',zhDesc:'蘑菇的鲜和豆腐的嫩都化在汤里',enDesc:'Mushroom umami and soft tofu in broth'},
  {id:'veggie_stir',need:[['greens',1],['tomato',1]],cost:0,zh:'清炒时蔬',en:'Stir-fried greens',glyph:'🥬',zhDesc:'旺火快炒，颜色刚变得透亮就起锅',enDesc:'Flash-fried — greens still bright'},
  {id:'fish_soup',need:[['fish_carp',1]],cost:0,zh:'鲫鱼汤',en:'Crucian carp soup',glyph:'🍲',zhDesc:'鲫鱼下锅，小火煨成奶白的汤；可以吃，也可以送人',enDesc:'Simmer carp into a milky soup — eat it or gift it'}
];
// 食堂今日菜单（工分购买，买到的菜装进背包，到座位上吃）
const CANTEEN_MENU=[
  {id:'tomato_egg_rice',price:8,zh:'番茄炒蛋盖饭',en:'Tomato-egg rice bowl',glyph:'🍛'},
  {id:'chicken_rice',price:12,zh:'红烧鸡腿饭',en:'Braised chicken rice',glyph:'🍗'},
  {id:'noodle_soup',price:6,zh:'阳春面',en:'Plain noodle soup',glyph:'🍜'},
  {id:'seaweed_soup',price:4,zh:'紫菜蛋花汤',en:'Seaweed egg-drop soup',glyph:'🥣'},
  {id:'egg_fried_rice',price:7,zh:'蛋炒饭',en:'Egg fried rice',glyph:'🍚'},
  {id:'veggie_stir',price:5,zh:'清炒时蔬',en:'Stir-fried greens',glyph:'🥬'}
];
// 咖啡馆菜单（工分购买）
const CAFE_MENU=[
  {id:'americano',price:6,zh:'美式咖啡',en:'Americano',glyph:'☕'},
  {id:'latte',price:8,zh:'拿铁',en:'Latte',glyph:'🥛'},
  {id:'mocha',price:8,zh:'摩卡',en:'Mocha',glyph:'🍫'},
  {id:'cocoa',price:6,zh:'热可可',en:'Hot cocoa',glyph:'🍫'},
  {id:'coffee_cup',price:6,zh:'外带咖啡',en:'Takeaway coffee',glyph:'☕'}
];
// 集市摊位：菜摊（veg）/ 粮肉铺（store）
const MARKET={
  veg:{zh:'菜摊',en:'Veg stall',items:[['tomato',2],['greens',2],['potato',2],['carrot',2],['mushroom',3],['tofu',2]]},
  store:{zh:'粮肉铺',en:'Grain & meat shop',items:[['egg',1],['rice',2],['noodle',3],['chicken',5],['pork',6],['seaweed',2]]}
};
// 吃：饱腹度与经验；饮品另列
const FOOD={
  tomato_egg:{full:28,exp:14,lineZh:'酸甜的茄汁裹着嫩蛋，就着米饭能吃下两碗。',lineEn:'Sweet-tangy tomato coats soft eggs — easily two bowls of rice.'},
  tomato_egg_rice:{full:38,exp:16,lineZh:'一大勺番茄炒蛋浇在米饭上，汤汁把米粒都浸透了。',lineEn:'A big spoonful of tomato-egg over rice, sauce soaking every grain.'},
  chicken_rice:{full:42,exp:18,lineZh:'鸡腿炖得脱骨，酱汁拌饭咸香正好。',lineEn:'The chicken falls off the bone; the sauce is just right on rice.'},
  noodle_soup:{full:32,exp:14,lineZh:'面汤清亮，一口下去从嗓子暖到胃里。',lineEn:'Clear broth — warmth runs from throat to stomach.'},
  seaweed_soup:{full:20,exp:10,lineZh:'紫菜滑，蛋花嫩，汤是咸鲜的。',lineEn:'Slippery seaweed, silky egg ribbons, savoury broth.'},
  egg_fried_rice:{full:38,exp:16,lineZh:'米粒裹着蛋液，一口下去有锅气。',lineEn:'Each grain coated in egg — a proper wok breath.'},
  pork_rice:{full:46,exp:20,lineZh:'红烧肉入口即化，土豆吸满了肉汁。',lineEn:'Pork belly melts in the mouth; the potato drinks up the gravy.'},
  mushroom_tofu:{full:28,exp:13,lineZh:'香菇的鲜和豆腐的嫩都在汤里了。',lineEn:'Mushroom savour and soft tofu in one bowl.'},
  veggie_stir:{full:24,exp:12,lineZh:'旺火快炒，青菜还带着脆。',lineEn:'Flash-fried — the greens still have a crunch.'},
  fish_soup:{full:34,exp:18,lineZh:'汤已经熬成奶白色，鲜得舌头都打颤。',lineEn:'Simmered milky white — the flavour makes your tongue tingle.'},
  home_cooked:{full:36,exp:16,lineZh:'家里的味道，吃着吃着就想起妈妈的手艺。',lineEn:"The taste of home — with every bite you think of Mum's cooking."}
,
  fish_bleak:{full:12,exp:6,lineZh:'白条油炸酥香，连刺都能嚼碎。',lineEn:'A delicious Silver bleak — warm and satisfying.'},
  fish_bream:{full:20,exp:9,lineZh:'鳊鱼腹脂厚，红烧最下饭。',lineEn:'A delicious Bream — warm and satisfying.'},
  fish_tilapia:{full:19,exp:8,lineZh:'罗非鱼肉厚少刺，香煎两面金黄。',lineEn:'A delicious Tilapia — warm and satisfying.'},
  fish_bitterling:{full:12,exp:7,lineZh:'小鳑鲏煮汤鲜甜，撒点葱花正好。',lineEn:'A delicious Bitterling — warm and satisfying.'},
  fish_grass:{full:28,exp:12,lineZh:'草鱼切片滑炒，嫩滑弹牙。',lineEn:'A delicious Grass carp — warm and satisfying.'},
  fish_bass:{full:32,exp:14,lineZh:'清蒸鲈鱼浇一勺豉油，鲜掉眉毛。',lineEn:'A delicious Perch — warm and satisfying.'},
  fish_mandarin:{full:34,exp:15,lineZh:'松鼠鳜鱼外酥里嫩，酸甜开胃。',lineEn:'A delicious Mandarin fish — warm and satisfying.'},
  fish_trout:{full:32,exp:14,lineZh:'虹鳟香煎带皮最香，油脂丰润。',lineEn:'A delicious Rainbow trout — warm and satisfying.'},
  fish_blackcarp:{full:30,exp:13,lineZh:'青鱼红烧酱香味浓，鱼肚肉最肥。',lineEn:'A delicious Black carp — warm and satisfying.'},
  fish_redcarp:{full:28,exp:17,lineZh:'红鲤煨豆腐汤色红亮，寓意年年有余。',lineEn:'A delicious Red carp — warm and satisfying.'},
  fish_salmon:{full:38,exp:20,lineZh:'银鲑鱼排粉嫩紧实，只有淡淡海盐香。',lineEn:'A delicious Mirror salmon — warm and satisfying.'},
  fish_pompano:{full:38,exp:21,lineZh:'金鲳干煎滴点柠檬汁，酥脆鲜香。',lineEn:'A delicious Golden pompano — warm and satisfying.'},
  fish_star_koi:{full:50,exp:36,lineZh:'传说吃了星辉龙鲤的人，接下来一周都会心想事成。',lineEn:'A delicious Starlit dragon koi — warm and satisfying.'},
  fish_moon_sturgeon:{full:56,exp:40,lineZh:'月白鲟鱼子酱拌米饭，鲜得说不出话。',lineEn:'A delicious Moonlit sturgeon — warm and satisfying.'},
  fish_golden_arowana:{full:58,exp:45,lineZh:'金辉入汤满室生香，喝完浑身暖洋洋。',lineEn:'A delicious Golden arowana — warm and satisfying.'}
};
const DRINK={
  americano:{full:4,exp:8,lineZh:'苦味干净，脑子一下子醒了。',lineEn:'Clean bitterness — your mind snaps awake.'},
  latte:{full:8,exp:10,lineZh:'奶泡绵密，咖啡的苦被温柔地包住。',lineEn:'Velvety foam softens the coffee bite.'},
  mocha:{full:10,exp:10,lineZh:'可可和咖啡混在一起，甜得很踏实。',lineEn:'Cocoa meets coffee — grounding sweetness.'},
  cocoa:{full:10,exp:8,lineZh:'热可可捧在手里，整个人都暖了。',lineEn:'A cup of hot cocoa warms you through.'},
  coffee_cup:{full:3,exp:6,lineZh:'纸杯外带，边走边喝，脚步都快了些。',lineEn:'A takeaway cup — you walk a little faster.'}
};
const itemOf=id=>ITEMS.find(x=>x.id===id)||{id,zh:id,en:id,glyph:'•'};
const EXTRAS={
  mo:{fav:'coffee_cup',liked:['book_note','fish_carp'],back:'book_note',lessonZh:'刨木头讲究顺着纹理走，急着逆纹推，木头会崩口。',lessonEn:'Plane with the grain — force it against the grain and the wood tears.'},
  tao:{fav:'flower',liked:['fish_koi','coffee_cup'],back:'flower',lessonZh:'拉坯的时候手要稳、心要慢，坯子才不会歪。',lessonEn:'Keep your hands steady and your mind slow on the wheel, and the pot stays true.'},
  zhi:{fav:'coffee_cup',liked:['flower','book_note'],back:'coffee_cup',lessonZh:'换线的时候先松经，再一点一点收紧，布面才平。',lessonEn:'Loosen the warp before changing thread, then tighten it bit by bit to keep the cloth even.'},
  jiang:{fav:'book_note',liked:['coffee_cup','fish_carp'],back:'book_note',lessonZh:'修东西先别急着拆，先看它是怎么动起来的。',lessonEn:'Before taking something apart, watch how it moves.'},
  xing:{fav:'star_sand',liked:['coffee_cup','book_note'],back:'star_sand',lessonZh:'看星星先别贪多，认准一颗，记牢它的位置。',lessonEn:"Don't chase every star — learn one well and remember where it sits."},
  he:{fav:'book_note',liked:['flower','coffee_cup'],back:'book_note',lessonZh:'整理书架时按你看它的方式摆，下一次就能顺手找到。',lessonEn:"Shelve books the way you'd look for them, and you'll find them easily next time."},
  man:{fav:'fish_carp',liked:['fish_koi','flower','fish_soup','home_cooked'],back:'fish_koi',lessonZh:'炖汤要先大火烧开，再小火慢慢煨，急不得。',lessonEn:'Bring soup to a boil, then let it simmer low — no rushing.'},
  tang:{fav:'flower',liked:['book_note','coffee_cup','fish_soup','home_cooked'],back:'flower',lessonZh:'手冲的时候水温别太高，九十度出头，苦味就少一点。',lessonEn:'Keep pour-over water just over ninety degrees — the bitterness stays gentle.'}
};
const affinityLevel=a=>a>=85?4:a>=60?3:a>=30?2:a>=10?1:0;
const affinityLevelName=a=>[['陌生','Stranger'],['点头之交','Acquaintance'],['朋友','Friend'],['好友','Close friend'],['挚友','Best friend']][affinityLevel(a)];
const b=(h,m,loc,zh,en)=>({fromMin:h*60+m,loc,actZh:zh,actEn:en});
const obs=(zh,en,tags,imp)=>({kind:'obs',zh,en,tags,imp});
const refl=(zh,en,tags)=>({kind:'reflect',zh,en,tags,imp:8});

const AGENT_DEFS=[
  {id:'mo',zh:'阿墨',en:'Mo',roleZh:'木工坊学徒',roleEn:'carpentry apprentice',shirt:'#B9803F',hair:'#2A1F1A',pants:'#33465E',skin:'#F5CDA6',hat:false,
    blocks:[b(0,0,'dorm','睡着了','fast asleep'),b(7,0,'canteen','吃早饭','having breakfast'),b(8,0,'workshop','刨木头，做今天的订单',"planing wood for today's orders"),b(12,0,'canteen','吃午饭','having lunch'),b(12,40,'workshop','接着做木工活','back at the workbench'),b(18,0,'canteen','吃晚饭','having dinner'),b(19,0,'plaza','溜达消食','strolling around the plaza'),b(21,30,'dorm','睡下了','fast asleep')],
    seeds:[obs('我答应今天把那张小木凳的榫头打磨好。','I promised to finish sanding the tenons on that little stool today.',['craft','plan'],5),obs('广场那棵树下很凉快，午休去那儿坐过。','The tree by the plaza is nice and shady — I sat there at noon.',['plaza'],3),refl('做木工最要紧的是耐心，急不得。','Carpentry is mostly patience — rushing never helps.',['craft'])]},
  {id:'tao',zh:'小陶',en:'Tao',roleZh:'陶窑学徒',roleEn:'pottery apprentice',shirt:'#C4693E',hair:'#4A3427',pants:'#5B3A22',skin:'#F0C39B',hat:false,
    blocks:[b(0,0,'dorm','睡着了','fast asleep'),b(7,20,'pond','发呆找灵感','daydreaming by the pond for ideas'),b(8,30,'kiln','拉坯，给陶罐找形状','throwing clay and shaping pots'),b(12,0,'canteen','吃午饭','having lunch'),b(13,0,'kiln','给陶坯上釉','glazing the unfired clay'),b(17,30,'pond','洗手，看一会儿鱼','washing up and watching the fish'),b(19,0,'canteen','吃晚饭','having dinner'),b(20,0,'plaza','看大家聊天','watching people chat on the plaza'),b(22,0,'dorm','睡着了','fast asleep')],
    seeds:[obs('今天拉坯的时候，泥总想歪到一边去。','The clay kept leaning to one side on the wheel today.',['craft'],4),obs('池塘的锦鲤今天游得特别慢。','The koi in the pond were swimming extra slowly today.',['pond'],3),refl('慢一点，东西才做得细。','Go slower and the work comes out finer.',['craft'])]},
  {id:'zhi',zh:'阿织',en:'Zhi',roleZh:'织造坊学徒',roleEn:'weaving apprentice',shirt:'#D65DB1',hair:'#2E2320',pants:'#4A3F63',skin:'#F5CDA6',hat:false,
    blocks:[b(0,0,'dorm','睡着了','fast asleep'),b(7,0,'cafe','喝一杯拿铁，理一理今天的线',"sipping a latte and sorting today's threads"),b(8,30,'weaving','织布，换新花样','weaving a new pattern'),b(12,0,'canteen','吃午饭','having lunch'),b(12,40,'weaving','整理经线','tending the warp threads'),b(18,0,'plaza','散步','taking a walk'),b(19,30,'cafe','坐在窗边看人来人往','watching people pass from the café window'),b(21,30,'dorm','睡着了','fast asleep')],
    seeds:[obs('新染的茜红很衬秋天的颜色。','The newly dyed madder red suits the autumn light.',['craft'],4),obs('咖啡馆窗边的位置很安静。','The window seat at the café is nice and quiet.',['food','cafe'],3),refl('把一根线织进布里，日子就有了纹路。','Weave one thread into the cloth and the day gains a texture.',['craft'])]},
  {id:'jiang',zh:'老匠',en:'Jiang',roleZh:'巧工阁店主',roleEn:'gadget shop owner',shirt:'#2F7E78',hair:'#E8E4DC',pants:'#3B3B3B',skin:'#E8B98E',hat:true,
    blocks:[b(0,0,'dorm','睡着了','fast asleep'),b(6,30,'pond','打太极，活动筋骨','practising tai chi by the pond'),b(8,0,'shop','开门修钟表、卖小器物','opening up to fix clocks and sell gadgets'),b(11,30,'canteen','吃午饭','having lunch'),b(12,30,'shop','教人修小齿轮','teaching people to fix small gears'),b(17,0,'library','翻旧图纸','digging through old blueprints'),b(18,30,'canteen','吃晚饭','having dinner'),b(19,30,'plaza','和人下棋聊天','playing chess and chatting on the plaza'),b(22,0,'dorm','睡觉','turning in for the night')],
    seeds:[obs('图书馆的旧图纸里有一张水车图，很有意思。','There is a lovely waterwheel drawing among the old blueprints at the library.',['books','craft'],5),obs('修东西之前，先弄清它是怎么坏的。','Before fixing something, find out how it broke.',['craft'],4),refl('东西旧了不可怕，修一修还能陪人很多年。','Old things are not scary — fix them and they stay with you for years.',['craft'])]},
  {id:'xing',zh:'星野',en:'Xing',roleZh:'星象台观测员',roleEn:'observatory keeper',shirt:'#3D5DBF',hair:'#1E1A17',pants:'#2C3E55',skin:'#F0C39B',hat:false,
    blocks:[b(0,0,'star','守夜观星，记录星图','keeping the night watch on the stars'),b(0,40,'dorm','补觉，天亮才睡','catching up on sleep until late morning'),b(9,30,'cafe','早午餐，配一杯咖啡','having brunch with a coffee'),b(10,30,'library','查星历，做观测记录','checking ephemerides at the library'),b(12,30,'canteen','吃午饭','having lunch'),b(13,20,'library','整理观测数据','sorting observation data'),b(17,0,'star','调试望远镜，等天黑','tuning the telescope for dusk'),b(21,0,'plaza','下来透透气','coming down for fresh air'),b(22,0,'star','观测夜空','observing the night sky')],
    seeds:[obs('昨晚云散得晚，只记下了木星的纹路。',"The clouds cleared late last night — I only logged Jupiter's bands.",['stars'],5),obs('星图桌的灯太暗了，该换一个。','The lamp on the star-chart table is too dim — it needs replacing.',['stars','craft'],3),refl('和宇宙比起来，今天的烦恼真的很小。',"Next to the universe, today's worries are very small.",['stars'])]},
  {id:'he',zh:'小禾',en:'He',roleZh:'图书馆管理员',roleEn:'librarian',shirt:'#8FA65A',hair:'#4A3427',pants:'#3B4A5A',skin:'#F5CDA6',hat:false,
    blocks:[b(0,0,'dorm','睡着了','fast asleep'),b(7,30,'cafe','买一杯燕麦拿铁','grabbing an oat latte'),b(8,30,'library','整理书架，登记新书','shelving books and logging new arrivals'),b(12,0,'canteen','吃午饭','having lunch'),b(13,0,'library','在借阅台值班','on the circulation desk'),b(18,0,'pond','下班后绕池塘走一圈','a lap around the pond after work'),b(19,0,'plaza','去广场坐坐','sitting on the plaza'),b(21,0,'dorm','回宿舍看书，准备睡觉','reading in the dorm before bed')],
    seeds:[obs('新到的图鉴要摆在靠窗那排。','The new illustrated guides go on the window shelf.',['books'],4),obs('昨天有人借走了《陶艺入门》，还没还。',"Someone borrowed 'Pottery Basics' yesterday and hasn't returned it yet.",['books','craft'],4),refl('书要有人翻才有意义，跟人一样。','A book means something only when someone opens it — like people.',['books'])]},
  {id:'man',zh:'阿满',en:'Man',roleZh:'食堂掌勺',roleEn:'canteen chef',shirt:'#E8A31C',hair:'#2A1F1A',pants:'#5B4636',skin:'#E8B98E',hat:true,
    blocks:[b(0,0,'dorm','睡着了','fast asleep'),b(6,0,'canteen','生火熬粥，准备早饭','lighting the stove for breakfast'),b(10,0,'canteen','揉面备午饭','prepping dough for lunch'),b(12,30,'canteen','给大伙打菜','serving lunch'),b(14,0,'cafe','歇一会，喝杯茶','taking a tea break at the café'),b(16,0,'canteen','切菜备晚饭','chopping vegetables for dinner'),b(18,0,'canteen','开饭，打菜','serving dinner'),b(19,30,'plaza','饭后溜达','a walk after dinner'),b(21,30,'dorm','收工睡觉','done for the day, off to sleep')],
    seeds:[obs('今天的汤炖得够火候。',"Today's soup simmered just right.",['food'],4),obs('食堂的番茄炒蛋最受欢迎，几乎每桌都点。','Tomato and egg is the canteen favourite — nearly every table orders it.',['food'],4),refl('把一顿饭做好，就是最实在的心意。','Cooking a good meal is the most down-to-earth kind of care.',['food'])]},
  {id:'tang',zh:'糖糖',en:'Tang',roleZh:'咖啡馆店主',roleEn:'café owner',shirt:'#E0556F',hair:'#4A2A1E',pants:'#3A2F4F',skin:'#F5CDA6',hat:false,
    blocks:[b(0,0,'dorm','睡着了','fast asleep'),b(6,40,'cafe','开门磨豆，热咖啡机','opening up and grinding beans'),b(10,0,'cafe','给熟客做手冲','pouring pour-overs for regulars'),b(14,0,'canteen','去食堂随便吃点','grabbing a quick bite at the canteen'),b(15,0,'library','翻一翻杂志','browsing magazines at the library'),b(17,0,'cafe','准备傍晚的生意','prepping for the evening rush'),b(21,30,'plaza','收摊后透透气','unwinding on the plaza after closing'),b(22,30,'dorm','回家睡觉','heading home to sleep')],
    seeds:[obs('阿织总点拿铁，老匠喝茶。','Zhi always orders a latte; Jiang takes tea.',['food','cafe'],4),obs('窗边的位置下午三点会有阳光照进来。','At three in the afternoon the sun comes in through the window seat.',['food','cafe'],3),refl('记住客人的口味，是开店最重要的小事。',"Remembering a regular's order is the most important small thing in running a café.",['food'])]}
];

const CHAT_SCRIPTS={
  craft:[
    {topic:'craft',lines:[[1,'今天手里的活儿有点磨人。','The work in my hands is being stubborn today.'],[0,'慢慢来，手熟了它就听话了。','Take it slow — it behaves once your hands know it.'],[1,'说得对，再磨一会儿。','Fair enough. A little more patience then.'],[0,'做完记得歇会儿眼睛。',"Rest your eyes when you're done."]]},
    {topic:'craft',lines:[[1,'手艺是练出来的，还是悟出来的？','Is craft practised, or is it something you come to see?'],[0,'多半是练出来的。',"Mostly practised, I'd say."],[1,'那我回去再多练几遍。',"Then I'll go practise a few more rounds."],[0,'哈哈，一起。','Ha — same here.']]}
  ],
  books:[
    {topic:'books',lines:[[1,'图书馆新到的那批书你翻了吗？','Have you looked at the new books at the library?'],[0,'翻了两本，插图很好看。','Two of them — the illustrations are lovely.'],[1,'回头借我看看。','Mind if I borrow one after you?'],[0,'当然，我帮你留着。',"Of course — I'll hold it for you."]]},
    {topic:'books',lines:[[1,'看得进书的时候，时间过得特别快。','Time flies when a book really pulls you in.'],[0,'所以我总舍不得关灯。',"That's why I hate turning off the lamp."],[1,'别熬太晚。',"Don't stay up too late."],[0,'知道啦。','I know, I know.']]}
  ],
  food:[
    {topic:'food',lines:[[1,'今天的味道闻着真不错。','It smells great today.'],[0,'刚出锅的，趁热。',"Fresh off the stove — eat it while it's hot."],[1,'那我待会也来一份。',"I'll grab a portion in a bit."],[0,'给你留着。',"I'll save you some."]]},
    {topic:'food',lines:[[1,'一杯热的，比什么都要提神。','Something hot wakes you up better than anything.'],[0,'对，尤其在下午。','True — especially in the afternoon.'],[1,'那明天也这个点见。','Same time tomorrow, then.'],[0,'好，老规矩。','Deal — the usual.']]}
  ],
  stars:[{topic:'stars',lines:[[1,'昨晚云散得晚，星星出来得也晚。','The clouds cleared late last night, and so did the stars.'],[0,'我抬头的时候只看见月亮。','When I looked up I only saw the moon.'],[1,'今晚应该更好看。','Tonight should be better.'],[0,'那晚上一起去看看。',"Let's go look tonight, then."]]}],
  plaza:[
    {topic:'plaza',lines:[[1,'今天镇上挺热闹的。','The town feels lively today.'],[0,'是啊，来散步的人不少。','It is — plenty of people out strolling.'],[1,'忙完来坐一会儿？',"Care to sit for a while when you're done?"],[0,'好，我待会儿过来。',"Sure, I'll come by in a bit."]]},
    {topic:'plaza',lines:[[1,'长椅那边风比较凉快。',"It's cooler over by the bench."],[0,'对着广场，看人来人往。','Facing the plaza, watching people pass.'],[1,'这日子真不错。',"That's the good life."],[0,'是啊，慢慢过。','It is. Take it slow.']]}
  ],
  pond:[{topic:'pond',lines:[[1,'池塘的水今天很静。','The pond is very still today.'],[0,'站一会儿，心也跟着静了。','Stand here a moment and your mind settles too.'],[1,'鱼好像也慢悠悠的。','The fish seem to be taking their time.'],[0,'慢慢来，比较快。','Slow is smooth, smooth is fast.']]}],
  dorm:[{topic:'dorm',lines:[[1,'回来啦？','Back already?'],[0,'嗯，歇口气再出门。','Yeah, catching my breath before heading out.'],[1,'别忘了吃饭。',"Don't forget to eat."],[0,'记着呢。',"It's on my mind."]]}]
};
const TOPIC_LABEL={craft:['手艺','craft'],books:['书','books'],food:['吃的','food'],stars:['星星','the stars'],plaza:['镇上的日子','life in town'],pond:['池塘','the pond'],dorm:['休息','resting'],study:['学习','studying'],player:['你','you'],name:['你的名字','your name']};
const TAG_WORDS=[
  ['name',['名字','叫什么','怎么称呼','name']],['plan',['计划','打算','安排','准备','接下来','plan','going to','schedule','tomorrow']],
  ['busy',['忙','在干','做什么','干什么','在干嘛','忙什么','doing','busy','up to']],
  ['study',['学习','考试','作业','复习','专注','背单词','study','exam','homework','focus','revision']],
  ['craft',['木工','陶','织','器物','工分','作坊','手艺','craft','wood','pottery','weav','coin','bench']],
  ['food',['咖啡','吃饭','食堂','饿','好吃','茶','拿铁','food','coffee','eat','hungry','canteen','lunch','dinner','cafe','café']],
  ['books',['书','图书馆','阅读','图纸','library','book','read']],
  ['stars',['星','夜空','月亮','星象','望远镜','star','night','moon','telescope']],
  ['cat',['猫','小猫','cat','kitten']],['pond',['池塘','鱼','pond','fish']],
  ['weather',['天气','下雨','晴','风','冷','热','weather','rain','sunny','wind']],
  ['town',['小镇','镇上','新鲜事','town','new']],['plaza',['广场','散步','长椅','plaza','bench']],
  ['dorm',['宿舍','睡觉','休息','dorm','sleep','rest']],['player',['我','记得','认识','me','remember','know']]
];
const LESSONS={
  player:['认识的人，会慢慢变成日子的一部分。','The people you meet slowly become part of your days.'],
  craft:['手艺和专注一样，都是一点点攒出来的。','Craft, like focus, is built one small step at a time.'],
  books:['书里总有答案，慢慢读就好。','Books always have an answer — just read slowly.'],
  food:['好好吃饭，才有力气做想做的事。',"Eat well, and you'll have the strength for the things you love."],
  stars:['抬头看看星星，很多烦恼就没那么大了。','Look up at the stars; troubles shrink a little.'],
  study:['把大目标拆小，一步步来反而更快。',"Break big goals into small steps — it's faster that way."],
  plaza:['慢下来的时候，才看得见身边的小事。','Slow down, and you start to see the little things.'],
  pond:['慢下来的时候，才看得见身边的小事。','Slow down, and you start to see the little things.'],
  likes:['能记住别人喜欢什么，是件很温柔的事。','Remembering what others like is a quiet kindness.']
};
const NEWS=[
  ['图书馆靠窗那排换了新书，听说插图很好看。','The library put new books on the window shelf — lovely illustrations, they say.'],
  ['木工坊的刨花今天堆得老高，阿墨忙了一整天。','Sawdust piled high at the Carpentry today — Mo has been busy all day.'],
  ['陶窑开了一炉新釉，小陶说颜色每一只都不一样。','A new glaze batch came out of the Kiln — Tao says no two pieces match.'],
  ['广场的长椅旁新搬来一盆花，傍晚坐着正舒服。','A new planter appeared by the plaza bench — lovely at dusk.'],
  ['星象台的灯昨晚亮到很晚，星野又记了半本星图。','The Observatory lamp burned late — Xing filled half a notebook with charts.']
];
const GENERIC=[
  ['嗯……让我想想。','Hmm… let me think about that.'],['这个我倒没想过，不过挺有意思的。',"I haven't thought about that — but it's interesting."],
  ['你这么一说，我记下了。',"Now that you mention it, I'll keep it in mind."],['说不好，但我愿意听你多讲两句。',"Not sure, but I'd like to hear more."],
  ['原来是这样。','Ah, I see.'],['我大概明白你的意思了。','I think I get what you mean.']
];

const SPEED=42, PAIR_COOLDOWN=65000, REFLECT_THRESHOLD=14;
const esc=s=>String(s).replace(/\\/g,'\\\\').replace(/\t/g,'\\t').replace(/\n/g,'\\n').replace(/\r/g,'');
function unesc(s){let out='';for(let i=0;i<s.length;i++){const c=s[i];if(c==='\\'&&i+1<s.length){const n=s[i+1];out+=n==='t'?'\t':n==='n'?'\n':n==='\\'?'\\':n;i++;}else out+=c;}return out;}
const pad2=n=>String(n).padStart(2,'0');

class TownAgents{
  constructor(opts){
    opts=opts||{};
    this.store=opts.store||null;
    this.clock=opts.clock||(()=>Date.now());
    this.playerName='小朝';
    this.lastPairTalk={};
    this.lastTick=0; this.dirty=false; this.lastSaveAt=0;
    this.bag={}; this.daily={}; this.claimed=new Set();
    this.people=AGENT_DEFS.map((def,index)=>({
      def,index,x:0,y:0,facing:1,locId:'dorm',blockFrom:-1,actZh:'',actEn:'',arrived:true,walking:false,path:[],
      memories:[],reflections:[],extras:[],lastReflectAt:0,metPlayer:false,bubbleZh:null,bubbleEn:null,bubbleUntil:0,
      queue:[],chatBusyUntil:0,lastPlayerTalk:0,affinity:0,giftLevel:0,followUntil:0,nextGreetAt:0,romance:false,
      get isAsleep(){return this.actZh.indexOf('睡')>=0;}
    }));
    const now=this.clock();
    if(!this.loadState(now)) this.seedAll(now);
    this.placeAll(now);
  }
  setPlayerName(n){ n=String(n||'').trim().slice(0,12); if(n&&n!==this.playerName){this.playerName=n;this.dirty=true;} }
  person(id){ return this.people.find(p=>p.def.id===id)||null; }
  minuteOfDay(ms){ const d=new Date(ms); return d.getHours()*60+d.getMinutes(); }
  hhmm(min){ const m=((min%1440)+1440)%1440; return pad2(Math.floor(m/60))+':'+pad2(m%60); }
  blockAt(def,minute){ let cur=def.blocks[def.blocks.length-1]; for(const b of def.blocks){ if(minute>=b.fromMin) cur=b; else break; } return cur; }
  nextBlock(def,minute){ for(const b of def.blocks) if(b.fromMin>minute) return b; return def.blocks[0]||null; }
  anchorOf(locId,index){ const s=spotOf(locId); const dx=((index%5)-2)*21, dy=(Math.floor(index/5)-0.5)*12; return {x:s.x+dx,y:s.y+dy}; }
  placeAll(now){
    const minute=this.minuteOfDay(now);
    for(const p of this.people){
      const blk=this.blockAt(p.def,minute);
      p.blockFrom=blk.fromMin; p.locId=blk.loc; p.actZh=blk.actZh; p.actEn=blk.actEn;
      const a=this.anchorOf(blk.loc,p.index); p.x=a.x; p.y=a.y; p.arrived=true; p.walking=false; p.path=[];
    }
  }
  routeTo(p,locId){
    const t=this.anchorOf(locId,p.index), sx=p.x, sy=p.y, out=[];
    const NORTH=141, SOUTH=274;
    const toN=t.y<200, fromN=sy<200;
    if(spotOf(locId).id==='dorm'||p.locId==='dorm'){ return [{x:t.x,y:t.y}]; }
    if(toN===fromN){ return [{x:t.x,y:t.y}]; }
    const lane=(locId==='cafe'||p.locId==='cafe')?162:300;
    if(toN){ // south -> north
      out.push({x:(sx===lane?sx:lane),y:SOUTH});
      out.push({x:lane,y:NORTH});
      out.push({x:t.x,y:NORTH});
      out.push({x:t.x,y:t.y});
    } else { // north -> south
      out.push({x:(sx===lane?sx:lane),y:NORTH});
      out.push({x:lane,y:SOUTH});
      out.push({x:t.x,y:SOUTH});
      out.push({x:t.x,y:t.y});
    }
    const res=[];
    for(const pt of out){ const last=res[res.length-1]; if(!last||Math.abs(last.x-pt.x)>0.5||Math.abs(last.y-pt.y)>0.5) res.push(pt); }
    return res;
  }
  tick(nowMs,playerX,playerY,indoor,running){
    const dt=this.lastTick===0?0:Math.max(0,Math.min(0.1,(nowMs-this.lastTick)/1000));
    this.lastTick=nowMs;
    const minute=this.minuteOfDay(nowMs);
    for(const p of this.people){
      if(p.followUntil>0){
        if(indoor||nowMs>=p.followUntil){ p.followUntil=0; p.blockFrom=-1; }
        else {
          const tx=playerX+((p.index%3)-1)*13, ty=playerY+12+(p.index%2)*7;
          const fdx=tx-p.x, fdy=ty-p.y, fd=Math.hypot(fdx,fdy), stepF=SPEED*1.25*dt;
          if(fd>16&&stepF>0){ const mv=Math.min(stepF,fd-14); p.x+=fdx/fd*mv; p.y+=fdy/fd*mv; p.walking=true; p.arrived=false; if(Math.abs(fdx)>0.5) p.facing=fdx>0?1:-1; }
          else { p.walking=false; p.arrived=true; }
          p.locId='plaza'; p.actZh='陪你散步'; p.actEn='walking with you'; p.blockFrom=-2;
          const fh=p.queue[0];
          if(fh&&nowMs>=fh.at){ p.queue.shift(); p.bubbleZh=fh.zh; p.bubbleEn=fh.en; p.bubbleUntil=fh.until; }
          continue;
        }
      }
      const blk=this.blockAt(p.def,minute);
      if(blk.fromMin!==p.blockFrom){
        p.blockFrom=blk.fromMin; p.locId=blk.loc; p.actZh=blk.actZh; p.actEn=blk.actEn; p.arrived=false; p.path=this.routeTo(p,blk.loc);
      }
      let step=SPEED*dt;
      while(step>0&&p.path.length){
        const to=p.path[0]; const dx=to.x-p.x, dy=to.y-p.y, d=Math.hypot(dx,dy);
        if(d<=step||d<0.5){ p.x=to.x; p.y=to.y; p.path.shift(); step-=d; }
        else { p.x+=dx/d*step; p.y+=dy/d*step; if(Math.abs(dx)>0.5) p.facing=dx>0?1:-1; step=0; }
      }
      p.arrived=p.path.length===0; p.walking=!p.arrived;
      const head=p.queue[0];
      if(head&&nowMs>=head.at){ p.queue.shift(); p.bubbleZh=head.zh; p.bubbleEn=head.en; p.bubbleUntil=head.until; }
      if(!indoor&&p.affinity>=30&&!p.isAsleep&&nowMs>=p.nextGreetAt&&!p.queue.length&&nowMs>=p.bubbleUntil){
        const gx=playerX-p.x, gy=playerY-p.y;
        if(gx*gx+gy*gy<62*62){
          const pick=(Math.floor(nowMs/1000)+p.index)%3;
          const warm=[{zh:'嘿，'+this.playerName+'！又见面啦。',en:'Hey '+this.playerName+'! Good to see you again.'},{zh:this.playerName+'，今天也来镇上逛逛？',en:this.playerName+', out for a stroll today too?'},{zh:this.playerName+'，我正想着你呢。',en:this.playerName+' — I was just thinking about you.'}][pick];
          p.queue.push({at:nowMs,until:nowMs+2300,zh:warm.zh,en:warm.en});
          p.nextGreetAt=nowMs+100000;
          p.facing=gx>0?1:-1;
        }
      }
    }
    if(!indoor){
      for(let i=0;i<this.people.length;i++) for(let j=i+1;j<this.people.length;j++){
        const a=this.people[i], c=this.people[j];
        if(a.locId!==c.locId) continue;
        if(a.locId==='dorm') continue;
        if(!a.arrived||!c.arrived) continue;
        if(a.isAsleep||c.isAsleep) continue;
        if(nowMs<a.chatBusyUntil||nowMs<c.chatBusyUntil) continue;
        if(nowMs<a.lastPlayerTalk+6000||nowMs<c.lastPlayerTalk+6000) continue;
        const key=a.def.id+'|'+c.def.id;
        if(nowMs-(this.lastPairTalk[key]||0)<PAIR_COOLDOWN) continue;
        this.lastPairTalk[key]=nowMs;
        this.startAgentChat(a,c,nowMs);
      }
    }
    if(this.dirty&&nowMs-this.lastSaveAt>4000) this.saveState();
  }
  startAgentChat(a,b,nowMs){
    const spot=spotOf(a.locId);
    const scripts=CHAT_SCRIPTS[spot.topic]||CHAT_SCRIPTS.plaza;
    const script=scripts[(Math.floor(nowMs/60000)+a.index+b.index)%scripts.length];
    let at=nowMs+200;
    for(const ln of script.lines){
      const p=ln[0]?a:b; const dur=Math.max(1900,Math.min(3800,ln[1].length*95));
      p.queue.push({at,until:at+dur,zh:ln[1],en:ln[2]});
      at+=dur+150;
    }
    a.chatBusyUntil=at+4000; b.chatBusyUntil=at+4000;
    const label=TOPIC_LABEL[script.topic]||['日常','everyday things'];
    this.addMem(a,'dialog','我和'+b.def.zh+'在'+spot.zh+'聊了几句'+label[0]+'的事。','I chatted with '+b.def.en+' about '+label[1]+' at the '+spot.en+'.',[script.topic,'chat',b.def.id],4,nowMs);
    this.addMem(b,'dialog','我和'+a.def.zh+'在'+spot.zh+'聊了几句'+label[0]+'的事。','I chatted with '+a.def.en+' about '+label[1]+' at the '+spot.en+'.',[script.topic,'chat',a.def.id],4,nowMs);
    this.maybeReflect(a,nowMs); this.maybeReflect(b,nowMs);
  }
  nearAgent(x,y,radius){ radius=radius||30; let best=null,bd=radius*radius; for(const p of this.people){ const dx=p.x-x,dy=p.y-y,d=dx*dx+dy*dy; if(d<bd){bd=d;best=p;} } return best; }
  activeBubble(p,nowMs){ return (nowMs<p.bubbleUntil&&p.bubbleZh)?{zh:p.bubbleZh,en:p.bubbleEn||p.bubbleZh}:null; }
  pushBubble(id,line,nowMs,durMs){ const p=this.person(id); if(!p)return; p.bubbleZh=line.zh; p.bubbleEn=line.en; p.bubbleUntil=nowMs+(durMs||4200); p.lastPlayerTalk=nowMs; }
  addMem(p,kind,zh,en,tags,imp,nowMs){
    const m={kind,zh,en,tags:Array.from(new Set(tags)),importance:Math.max(1,Math.min(10,imp)),ts:nowMs,lastAccess:nowMs};
    p.memories.push(m);
    if(kind==='reflect'){ p.reflections.push(m); if(p.reflections.length>8) p.reflections.shift(); }
    if(p.memories.length>72){ const idx=p.memories.findIndex(x=>x.kind!=='reflect'&&x.importance<=4); if(idx>=0) p.memories.splice(idx,1); else p.memories.shift(); }
    this.dirty=true;
  }
  recall(p,qTags,k,nowMs){
    const hits=[];
    for(const m of p.memories){
      if(m.kind==='reflect') continue;
      const overlap=m.tags.filter(t=>qTags.indexOf(t)>=0).length;
      if(qTags.length&&overlap<=0) continue;
      const rel=qTags.length?overlap/qTags.length:0;
      const hours=Math.max(0,nowMs-m.lastAccess)/3600000;
      const rec=Math.pow(0.995,hours);
      const score=rel*1.4+rec*0.7+(m.importance/10)*0.9;
      hits.push({m,score,overlap});
    }
    hits.sort((a,b)=>b.score-a.score||b.m.importance-a.m.importance||b.m.ts-a.m.ts);
    const top=hits.slice(0,k);
    top.forEach(h=>{h.m.lastAccess=nowMs;});
    return top.map(h=>h.m);
  }
  maybeReflect(p,nowMs){
    const pending=p.memories.filter(m=>m.kind!=='reflect'&&m.ts>p.lastReflectAt);
    if(pending.reduce((s,m)=>s+m.importance,0)<REFLECT_THRESHOLD) return;
    const top=pending.slice().sort((a,b)=>(b.importance*10+(b.ts-p.lastReflectAt)/600000)-(a.importance*10+(a.ts-p.lastReflectAt)/600000)).slice(0,3);
    const tw={};
    for(const m of top) for(const t of m.tags) tw[t]=(tw[t]||0)+m.importance;
    const cand=Object.entries(tw).filter(([k])=>['chat','meet','plan','reflect'].indexOf(k)<0&&k.length>=3&&k.length<=12).sort((a,b)=>b[1]-a[1]);
    const dominant=cand.length?cand[0][0]:'default';
    const lesson=LESSONS[dominant]||['把每天的小事做好，日子就会亮起来。','Do the small things well, and the days light up.'];
    const zh='最近我常想起：'+top.map(m=>m.zh).join(' ')+' 我想，'+lesson[0];
    const en='Lately I keep thinking about: '+top.map(m=>m.en).join(' ')+' I suppose '+lesson[1];
    const tags=Array.from(new Set(top.flatMap(m=>m.tags).concat([dominant,'reflect'])));
    this.addMem(p,'reflect',zh,en,tags,8,nowMs);
    p.lastReflectAt=nowMs; this.dirty=true;
  }
  greetingWord(minute){
    if(minute<300) return ['夜深了，','It\'s late. '];
    if(minute<660) return ['早上好！','Good morning! '];
    if(minute<840) return ['中午好！','Good afternoon! '];
    if(minute<1080) return ['下午好！','Good afternoon! '];
    if(minute<1380) return ['晚上好！','Good evening! '];
    return ['夜深了，','It\'s late. '];
  }
  greet(id,nowMs){
    const p=this.person(id); if(!p) return {zh:'……',en:'…'};
    const g=this.greetingWord(this.minuteOfDay(nowMs)); const spot=spotOf(p.locId);
    const tail=(p.affinity>=60)?['见到你真开心。',' I\'m really glad to see you.']:(p.affinity>=30?['今天也来啦，真好。',' You\'re here again — nice.']:['','']);
    const zh=g[0]+'我是'+p.def.zh+'，'+p.def.roleZh+'。这会儿我在'+spot.zh+p.actZh+'。'+tail[0];
    const en=g[1]+"I'm "+p.def.en+', '+p.def.roleEn+". Right now I'm at the "+spot.en+' — '+p.actEn+'.'+tail[1];
    p.lastPlayerTalk=nowMs;
    if(!p.metPlayer){
      p.metPlayer=true;
      this.addMem(p,'chat',this.playerName+'第一次来和我说话，我们算是认识了。',this.playerName+" came over to talk for the first time — we're properly acquainted now.",['player','meet'],4,nowMs);
      this.maybeReflect(p,nowMs);
    }
    return {zh,en};
  }
  topics(){ return [
    {id:'busy',zh:'你在忙什么？',en:'What are you up to?'},
    {id:'plan',zh:'今天有什么打算？',en:'Any plans for today?'},
    {id:'recall',zh:'你还记得我吗？',en:'Do you remember me?'},
    {id:'town',zh:'镇上有什么新鲜事？',en:"What's new in town?"}
  ]; }
  ask(id,topicId,nowMs){
    const p=this.person(id); if(!p) return {zh:'……',en:'…'};
    let ans;
    if(topicId==='busy') ans=this.busyReply(p,nowMs);
    else if(topicId==='plan') ans=this.dayReply(p,nowMs);
    else if(topicId==='recall') ans=this.recallReply(p,['player'],nowMs);
    else if(topicId==='town') ans=this.townReply(p,nowMs);
    else ans=this.busyReply(p,nowMs);
    this.bump(nowMs,'talk_'+id);
    const topicZh={busy:'忙什么',plan:'今天的打算',recall:'还记不记得我',town:'镇上的新鲜事'}[topicId]||'近况';
    const topicEn={busy:"what I'm up to",plan:"today's plans",recall:'whether I remember them',town:"what's new in town"}[topicId]||'how things are going';
    const tags=(topicId==='busy'||topicId==='plan')?['player','plan']:(topicId==='recall'?['player']:['player','town']);
    this.addMem(p,'chat',this.playerName+'来问我'+topicZh+'。',this.playerName+' asked me about '+topicEn+'.',tags,2,nowMs);
    p.lastPlayerTalk=nowMs; this.maybeReflect(p,nowMs);
    return ans;
  }
  busyReply(p,nowMs){
    const minute=this.minuteOfDay(nowMs); const spot=spotOf(p.locId); const next=this.nextBlock(p.def,minute);
    let zh='这会儿我在'+spot.zh+p.actZh+'。';
    let en="Right now I'm at the "+spot.en+' — '+p.actEn+'.';
    if(next){
      const ns=spotOf(next.loc); const isTomorrow=next.fromMin<=minute;
      zh+=isTomorrow?('等明天'+this.hhmm(next.fromMin)+'，我打算去'+ns.zh+next.actZh+'。'):('等 '+this.hhmm(next.fromMin)+' 过后，我打算去'+ns.zh+next.actZh+'。');
      en+=isTomorrow?(' Tomorrow around '+this.hhmm(next.fromMin)+' I plan to be at the '+ns.en+' — '+next.actEn+'.'):(' After '+this.hhmm(next.fromMin)+' I plan to head to the '+ns.en+' — '+next.actEn+'.');
    }
    const ex=p.extras[p.extras.length-1];
    if(ex&&nowMs-ex.at<12*3600000){ zh+='对了，'+ex.zh; en+=' Oh, and '+ex.en; }
    return {zh,en};
  }
  dayReply(p,nowMs){
    const minute=this.minuteOfDay(nowMs); const rest=p.def.blocks.filter(x=>x.fromMin>minute).slice(0,4);
    if(!rest.length){ const spot=spotOf(p.locId); return {zh:'今天剩下的时间我打算留在'+spot.zh+p.actZh+'。',en:"For the rest of today I'll stay at the "+spot.en+' — '+p.actEn+'.'}; }
    return {
      zh:'今天的安排大概是：'+rest.map(x=>this.hhmm(x.fromMin)+' '+spotOf(x.loc).zh+x.actZh).join('；')+'。',
      en:'My plan today: '+rest.map(x=>this.hhmm(x.fromMin)+' · '+spotOf(x.loc).en+' — '+x.actEn).join('; ')+'.'
    };
  }
  recallReply(p,tags,nowMs){
    const hits=this.recall(p,tags,1,nowMs);
    if(!hits.length){ const spot=spotOf(p.locId); return {zh:'我们好像还没好好聊过？我是'+p.def.zh+'，'+p.def.roleZh+'，常在'+spot.zh+'。',en:"I don't think we've really talked yet? I'm "+p.def.en+', '+p.def.roleEn+' — usually around the '+spot.en+'.'}; }
    return { zh:'当然记得。'+hits.map(m=>m.zh).join(' '), en:'Of course I remember. '+hits.map(m=>m.en).join(' ') };
  }
  townReply(p,nowMs){
    const r=p.reflections[p.reflections.length-1];
    if(r) return {zh:'要说新鲜事……'+r.zh,en:"What's new… "+r.en};
    const n=NEWS[(p.memories.length+p.index)%NEWS.length];
    return {zh:n[0],en:n[1]};
  }
  detectTags(text){
    const low=text.toLowerCase(); const out=[];
    for(const [tag,words] of TAG_WORDS) if(words.some(w=>low.indexOf(w)>=0)) out.push(tag);
    if(!out.length&&/[^\x00-\x7f]/.test(text)) out.push('chat');
    return out;
  }
  say(id,raw,nowMs){
    const p=this.person(id); if(!p) return {zh:'……',en:'…'};
    const text=String(raw||'').trim().replace(/\n/g,' ').slice(0,120);
    if(!text) return {zh:'嗯？你刚才想说什么？',en:'Hm? What were you going to say?'};
    const low=text.toLowerCase();
    const tags=this.detectTags(text);
    p.lastPlayerTalk=nowMs;
    this.bump(nowMs,'talk_'+id);
    const mName=/(?:我叫|我的名字是|叫我|我是)\s*([^\s，。,.!?！？~]{1,10})/.exec(text);
    const mNameEn=/(?:my name is|i am|i'm|call me)\s+([a-z][a-z0-9 _-]{0,14})/i.exec(text);
    const rawName=((mName?mName[1]:mNameEn?mNameEn[1]:'')||'').trim();
    const badName=!rawName||/[什么谁哪啥吗？?]/.test(rawName)||['what','who','how','where','when','why','which','your','my'].indexOf(rawName.toLowerCase())>=0;
    if((mName||mNameEn)&&!badName){
      const nm=rawName.slice(0,14);
      this.addMem(p,'chat',this.playerName+'告诉我，ta叫'+nm+'。',this.playerName+' told me their name is '+nm+'.',Array.from(new Set(tags.concat(['player','name']))),7,nowMs);
      this.maybeReflect(p,nowMs);
      return {zh:'记住啦，'+nm+'。很高兴认识你，以后在镇上碰到就打个招呼。',en:'Got it — '+nm+". Nice to meet you; I'll say hi whenever we pass in town."};
    }
    const likes=['喜欢','最爱','热爱','讨厌','不喜欢','爱','like','love','hate','favorite','favourite'].some(w=>low.indexOf(w)>=0);
    if(likes){
      this.addMem(p,'chat',this.playerName+'告诉我：'+text,this.playerName+' told me: '+text,Array.from(new Set(tags.concat(['player','likes']))),6,nowMs);
      this.maybeReflect(p,nowMs);
      return {zh:'原来是这样，我记下了。以后再聊到，我会想起你说过的话。',en:"Good to know — I'll remember that. I'll think of it next time we talk about it."};
    }
    this.addMem(p,'chat',this.playerName+'跟我说：'+text,this.playerName+' told me: '+text,Array.from(new Set(tags.concat(['player']))),tags.length?4:3,nowMs);
    this.maybeReflect(p,nowMs);
    const isQ=/[？?]/.test(text)||['吗','呢','什么','怎么','为什么','记得','认识','哪'].some(w=>text.indexOf(w)>=0)||/\b(what|why|how|when|where|who|do you|did you|remember|know)\b/i.test(text);
    const qTags=tags.filter(t=>t!=='player'&&t!=='chat');
    if(isQ){
      if(qTags.indexOf('busy')>=0) return this.busyReply(p,nowMs);
      if(qTags.indexOf('plan')>=0) return this.dayReply(p,nowMs);
      const q=qTags.length?qTags:['player'];
      const hits=this.recall(p,q,1,nowMs);
      if(hits.length){
        const label=TOPIC_LABEL[q[0]]||['这个','that'];
        return {zh:'说到'+label[0]+'，我想起：'+hits.map(m=>m.zh).join(' '),en:'Speaking of '+label[1]+', I remember: '+hits.map(m=>m.en).join(' ')};
      }
    }
    const g=GENERIC[(p.memories.length+tags.length)%GENERIC.length];
    return {zh:g[0],en:g[1]};
  }
  observeStartFocus(nowMs){
    for(const p of this.people) this.addMem(p,'obs',this.playerName+'在木工坊开工，要专注一会儿。',this.playerName+' just started a focus session at the Carpentry.',['player','focus','craft','study'],3,nowMs);
    const mo=this.person('mo'), he=this.person('he');
    if(mo){ mo.extras=mo.extras.filter(e=>e.zh.indexOf('专注得怎么样')<0); mo.extras.push({zh:'晚点我想去木工坊看看'+this.playerName+'专注得怎么样。',en:'I want to check on '+this.playerName+"'s focus session at the Carpentry later.",at:nowMs}); if(mo.extras.length>3) mo.extras.shift(); }
    if(he){ he.extras=he.extras.filter(e=>e.zh.indexOf('番茄')<0); he.extras.push({zh:'晚饭给'+this.playerName+'留一份番茄炒蛋，专注完会饿。',en:'Save '+this.playerName+' a portion of tomato and egg for dinner — focusing works up an appetite.',at:nowMs}); if(he.extras.length>3) he.extras.shift(); }
    this.dirty=true;
  }
  observeCraft(itemZh,itemEn,nowMs){
    for(const p of this.people){
      this.addMem(p,'obs','广场上多了一件'+itemZh+'，是'+this.playerName+'摆出来的。','A new '+itemEn+' is on display on the plaza — '+this.playerName+' put it there.',['player','craft','plaza'],4,nowMs);
      this.maybeReflect(p,nowMs);
    }
    this.dirty=true;
  }
  planRows(id,nowMs){
    const p=this.person(id); if(!p) return [];
    const minute=this.minuteOfDay(nowMs); const rows=[];
    const blk=this.blockAt(p.def,minute);
    rows.push({zh:'现在 · '+spotOf(blk.loc).zh+' · '+blk.actZh,en:'Now · '+spotOf(blk.loc).en+' · '+blk.actEn,current:true});
    for(const b of p.def.blocks.filter(x=>x.fromMin>minute).slice(0,4)) rows.push({zh:this.hhmm(b.fromMin)+' · '+spotOf(b.loc).zh+' · '+b.actZh,en:this.hhmm(b.fromMin)+' · '+spotOf(b.loc).en+' · '+b.actEn,current:false});
    for(const e of p.extras.slice(-2)) rows.push({zh:'额外计划 · '+e.zh,en:'Extra plan · '+e.en,current:false});
    return rows;
  }
  memoriesOf(id,limit){ const p=this.person(id); if(!p) return []; return p.memories.filter(m=>m.kind!=='reflect').slice().sort((a,b)=>b.ts-a.ts).slice(0,limit||14); }
  reflectionsOf(id){ const p=this.person(id); if(!p) return []; return p.reflections.slice().sort((a,b)=>b.ts-a.ts).slice(0,4); }
  serialize(){
    const sb=['ZTA1','n\t'+esc(this.playerName)];
    for(const k of Object.keys(this.bag)) if(this.bag[k]>0) sb.push('b\t'+k+'\t'+this.bag[k]);
    for(const p of this.people){
      sb.push('a\t'+p.def.id+'\t'+p.lastReflectAt+'\t'+(p.metPlayer?1:0)+'\t'+(p.affinity||0)+'\t'+(p.giftLevel||0)+'\t'+(p.romance?1:0));
      for(const m of p.memories) sb.push('m\t'+m.kind+'\t'+m.importance+'\t'+m.ts+'\t'+m.lastAccess+'\t'+m.tags.join(',')+'\t'+esc(m.zh)+'\t'+esc(m.en));
    }
    const today=this.dayEpoch(this.clock());
    for(const k of Object.keys(this.daily)){
      const d=parseInt(k.split('|')[0],10); if(!isNaN(d)&&d>=today-1&&this.daily[k]!==0) sb.push('d\t'+k+'\t'+this.daily[k]);
    }
    for(const q of this.claimed) sb.push('c\t'+q);
    return sb.join('\n');
  }
  deserialize(data,now){
    const lines=String(data||'').split('\n');
    if(!lines.length||lines[0].trim()!=='ZTA1') return false;
    const loaded=new Set(); let any=false, cur=null;
    this.bag={}; this.daily={}; this.claimed=new Set();
    try{
      for(let i=1;i<lines.length;i++){
        const ln=lines[i]; if(!ln) continue; const f=ln.split('\t');
        if(f[0]==='n'){ if(f.length>1&&unesc(f[1])) this.playerName=unesc(f[1]); }
        else if(f[0]==='b'){ const n=parseInt(f[2],10)||0; if(f[1]&&n>0) this.bag[f[1]]=n; }
        else if(f[0]==='d'){ if(f.length>=3){ const v=parseInt(f[2],10)||0; if(v) this.daily[f[1]]=v; } }
        else if(f[0]==='c'){ if(f[1]) this.claimed.add(f[1]); }
        else if(f[0]==='a'){
          const p=this.people.find(x=>x.def.id===f[1]);
          if(!p){cur=null;continue;}
          any=true; p.memories=[]; p.reflections=[]; p.extras=[];
          p.lastReflectAt=parseInt(f[2],10)||0; p.metPlayer=f[3]==='1';
          p.affinity=Math.max(0,Math.min(100,parseInt(f[4],10)||0));
          p.giftLevel=Math.max(0,Math.min(4,parseInt(f[5],10)||0));
          p.followUntil=0; p.romance=f.length>6&&f[6]==='1';
          loaded.add(p.def.id); cur=p;
        } else if(f[0]==='m'){
          if(!cur||f.length<8) continue;
          const m={kind:f[1],importance:parseInt(f[2],10)||3,ts:parseInt(f[3],10)||now,lastAccess:parseInt(f[4],10)||now,tags:f[5]?f[5].split(','):[],zh:unesc(f[6]),en:unesc(f[7])};
          cur.memories.push(m); if(m.kind==='reflect') cur.reflections.push(m);
        }
      }
    }catch(e){ return false; }
    if(!any) return false;
    for(const p of this.people) if(!loaded.has(p.def.id)) this.seedPerson(p,now);
    return true;
  }
  seedPerson(p,now){
    p.memories=[]; p.reflections=[]; let k=0;
    for(const s of p.def.seeds){
      const isR=s.kind==='reflect';
      const ts=isR?now-(p.index+2)*3600000:now-(p.index+1)*3600000-k*1800000;
      const m={kind:s.kind,zh:s.zh,en:s.en,tags:s.tags.slice(),importance:s.imp,ts,lastAccess:ts};
      p.memories.push(m); if(isR) p.reflections.push(m); k++;
    }
    p.lastReflectAt=now-1000;
  }
  seedAll(now){ for(const p of this.people) this.seedPerson(p,now); this.dirty=true; }
  loadState(now){
    let raw=null; try{ raw=this.store?this.store.load():null; }catch(e){ raw=null; }
    if(!raw) return false;
    return this.deserialize(raw,now);
  }
  // ---------------------------------------------------------- 小镇生活：背包 · 好感 · 委托 · 钓鱼 · 采集
  dayEpoch(nowMs){ const d=new Date(nowMs); return Math.floor((Date.UTC(d.getFullYear(),d.getMonth(),d.getDate()))/86400000); }
  cnt(nowMs,key){ return this.daily[this.dayEpoch(nowMs)+'|'+key]||0; }
  bump(nowMs,key,n){ const k=this.dayEpoch(nowMs)+'|'+key; this.daily[k]=(this.daily[k]||0)+(n||1); this.dirty=true; }
  bagCount(id){ return this.bag[id]||0; }
  bagList(){ return ITEMS.map(it=>({item:it,count:this.bagCount(it.id)})).filter(x=>x.count>0); }
  addItem(id,n){ n=n||1; if(!n) return; const cur=this.bagCount(id)+n; if(cur<=0) delete this.bag[id]; else this.bag[id]=cur; this.dirty=true; }
  affinityLevelOf(id){ const p=this.person(id); return affinityLevel(p?p.affinity:0); }
  give(id,itemId,nowMs){
    const p=this.person(id); if(!p) return {zh:'……',en:'…'};
    const item=itemOf(itemId);
    if(this.bagCount(itemId)<=0) return {zh:'你包里没有'+item.zh+'。',en:"You don't have any "+item.en+' in your bag.'};
    const ex=EXTRAS[id]; if(!ex) return {zh:'……',en:'…'};
    const dish=itemId==='fish_soup'||itemId==='home_cooked';
    const favored=ex.fav===itemId, liked=favored||dish||ex.liked.indexOf(itemId)>=0;
    const favKey='giftfav_'+id; const firstFavToday=favored&&this.cnt(nowMs,favKey)===0;
    const delta=firstFavToday?12:(liked?6:3);
    if(favored) this.bump(nowMs,favKey);
    this.addItem(itemId,-1);
    p.lastPlayerTalk=nowMs;
    this.addMem(p,'chat',this.playerName+'送了我一份'+item.zh+'。',this.playerName+' gave me a '+item.en+'.',['player','gift','likes'],favored?8:6,nowMs);
    this.bump(nowMs,'talk_'+id); this.bump(nowMs,'gift_'+id);
    p.affinity=Math.max(0,Math.min(100,p.affinity+delta));
    const after=affinityLevel(p.affinity);
    let zh,en;
    if(firstFavToday){ zh='哇，是'+item.zh+'！你怎么知道我喜欢这个……谢谢你，我会好好收着的。'; en='Oh — a '+item.en+'! How did you know I love this? Thank you, I\'ll keep it safe.'; }
    else if(liked){ zh='谢谢你，'+item.zh+'我挺喜欢的！'; en='Thank you — I quite like this '+item.en+'!'; }
    else { zh='谢谢你送我的'+item.zh+'，很贴心。'; en='Thanks for the '+item.en+' — that\'s thoughtful of you.'; }
    if(after>p.giftLevel){
      p.giftLevel=after; const back=itemOf(ex.back); this.addItem(ex.back,1);
      zh+='对了，这个'+back.zh+'送给你，算我的回礼。'; en+=' Here — take this '+back.en+' as a little something back.';
      const ln=affinityLevelName(p.affinity);
      this.addMem(p,'obs','我们的关系更近了一步（'+ln[0]+'），我送了'+this.playerName+'一份'+back.zh+'。','We grew closer ('+ln[1]+'); I gave '+this.playerName+' a '+back.en+'.',['player','meet'],7,nowMs);
    }
    this.maybeReflect(p,nowMs);
    return {zh,en};
  }
  invite(id,nowMs){
    const p=this.person(id); if(!p) return {zh:'……',en:'…'};
    p.lastPlayerTalk=nowMs; this.bump(nowMs,'talk_'+id);
    let r;
    if(p.affinity<15) r={zh:'我们还没那么熟呢……先多聊几次，或者送我点小东西吧？',en:"We're not that close yet… chat with me a few more times, or bring me a little something?"};
    else if(p.isAsleep) r={zh:'我已经回宿舍准备睡啦，明天再一起走吧。',en:"I'm already back at the dorm for the night — let's walk tomorrow."};
    else if(p.followUntil>nowMs) r={zh:'我正跟着你呢，走慢一点。',en:"I'm already walking with you — slow down a little."};
    else {
      p.followUntil=nowMs+45000; p.affinity=Math.max(0,Math.min(100,p.affinity+2));
      this.addMem(p,'chat',this.playerName+'邀我一起走走，我答应了。',this.playerName+' invited me for a walk — I said yes.',['player','walk','plaza'],5,nowMs);
      r={zh:'好呀，我陪你走一会儿，想去哪儿？',en:"Sure — I'll walk with you for a bit. Where to?"};
    }
    this.maybeReflect(p,nowMs);
    return r;
  }
  teach(id,nowMs){
    const p=this.person(id); if(!p) return {zh:'……',en:'…'};
    const ex=EXTRAS[id]; if(!ex) return {zh:'……',en:'…'};
    p.lastPlayerTalk=nowMs; this.bump(nowMs,'talk_'+id);
    if(p.affinity<10) return {zh:'我们才刚认识，等再熟一点，我就把压箱底的本事讲给你听。',en:"We've only just met — once we know each other a bit better, I'll share my best tricks."};
    if(this.cnt(nowMs,'teach_'+id)>=1) return {zh:'今天已经教过你一遍了，先消化消化，明天再讲新的。',en:"I've already taught you once today — let that settle, and come back tomorrow."};
    this.bump(nowMs,'teach_'+id);
    p.affinity=Math.max(0,Math.min(100,p.affinity+3));
    this.addMem(p,'chat',this.playerName+'请我教TA一点'+p.def.roleZh+'的本事，我讲了「'+ex.lessonZh+'」。',this.playerName+' asked me to teach them a trick of the '+p.def.roleEn+' — I told them: '+ex.lessonEn,['player','study','craft'],6,nowMs);
    this.maybeReflect(p,nowMs);
    return {zh:'这个我在行。记住了：'+ex.lessonZh,en:'This I know. Remember: '+ex.lessonEn};
  }
  collectVeggie(nowMs){
    if(this.cnt(nowMs,'veggie')>=2) return {zh:'菜畦今天已经摘过两回了，明天再来吧。',en:'You have picked the veg patch twice today — come back tomorrow.'};
    this.bump(nowMs,'veggie'); this.addItem('veggie',1);
    return {zh:'你在菜畦里摘了一把新鲜时蔬。（时蔬 +1，可卖工分或送给居民）',en:'You pick a handful of fresh vegetables from the patch. (Veg +1 — sell or gift)'};
  }
  wish(nowMs){
    if(this.cnt(nowMs,'wish')>=1) return {ok:false,zh:'今天已经在喷泉边许过愿了，明天再来吧。',en:'You already made a wish at the fountain today — come back tomorrow.'};
    this.bump(nowMs,'wish');
    const lines=[['你把一枚硬币投进喷泉，水花溅起一小圈彩虹：愿今天的任务都能按时完成。','You toss a coin into the fountain — a little rainbow of spray: may today tasks finish on time.'],['喷泉的水声哗啦啦，你在心里许了个愿：希望这一周的努力都算数。','The fountain splashes as you make a wish: may this week effort count.'],['你对着喷泉想了想今天最想做成的一件事，然后把它记在了心里。','You think of the one thing that matters most today, and hold it close.']];
    const l=lines[Math.floor(Math.random()*lines.length)];
    return {ok:true,zh:l[0]+'（小朝成长 +6）',en:l[1]+' (Xiaochao +6 growth)'};
  }
  collectFlower(nowMs){
    if(this.cnt(nowMs,'flower')>=3) return {zh:'今天的花圃已经被你采过了，明天再来吧。',en:"You've picked the flower bed clean for today — come back tomorrow."};
    this.bump(nowMs,'flower'); this.addItem('flower',1);
    return {zh:'你在花圃里挑了一小束开得最好的野花。（小野花 +1）',en:'You pick the best blooms from the flower bed. (Wildflower +1)'};
  }
  readBook(nowMs){
    if(this.cnt(nowMs,'read')>=2) return {zh:'今天已经读得够多了，让眼睛歇一歇吧。',en:"That's plenty of reading for today — give your eyes a rest."};
    this.bump(nowMs,'read'); this.addItem('book_note',1);
    return {zh:'你在靠窗的位置读了一会儿书，随手记下一篇读书笔记。（读书笔记 +1）',en:'You read for a while by the window and jot down a reading note. (Reading notes +1)'};
  }
  fish(nowMs,roll){
    if(roll===undefined) roll=Math.random();
    const itemId=roll<0.55?'fish_carp':roll<0.80?'fish_koi':roll<0.90?'star_sand':'old_boot';
    this.addItem(itemId,1);
    if(itemId==='fish_carp'||itemId==='fish_koi') this.bump(nowMs,'fish_good');
    this.bump(nowMs,'fish_any');
    const lines={
      old_boot:{zh:'提上来一只旧靴子……也算没空军。（旧靴子 +1）',en:"Up comes an old boot… at least it wasn't nothing. (Old boot +1)"},
      star_sand:{zh:'钩上来一小撮亮晶晶的星砂！（星砂 +1）',en:'You hook up a pinch of glittering star sand! (Star sand +1)'},
      fish_koi:{zh:'是条红白锦鲤！今天运气不错。（锦鲤 +1）',en:'A red-and-white koi! Luck is on your side today. (Koi +1)'},
      fish_carp:{zh:'钓上来一条活蹦乱跳的鲫鱼。（鲫鱼 +1）',en:'A lively crucian carp flops onto the bank. (Crucian carp +1)'}
    };
    return {itemId,line:lines[itemId]};
  }
  observeFocus(minutes,nowMs){ if(minutes>0) this.bump(nowMs,'focus_min',minutes); }
  // ---------------------------------------------------------- v2.1：回家 · 做菜 · 卖鱼 · 恋爱 · 亲情
  outdoors(){ return this.people.filter(p=>p.locId!=='dorm'); }
  /** 吃掉/喝掉背包里的一样东西：返回 {ok, full, exp, lineZh, lineEn}。 */
  eatItem(itemId,nowMs){
    const f=FOOD[itemId]||DRINK[itemId];
    if(!f) return {ok:false,zh:'这个现在吃不了。',en:"You can't eat that right now."};
    if(this.bagCount(itemId)<=0) return {ok:false,zh:'背包里没有这一份。',en:"There's none of that in your bag."};
    this.addItem(itemId,-1); this.bump(nowMs||Date.now(),'eat');
    return {ok:true,full:f.full||0,exp:f.exp||0,item:itemOf(itemId),lineZh:f.lineZh||'',lineEn:f.lineEn||''};
  }
  /** 吃东西给饱腹度；读一下凉着/热着？暂统一按照菜谱固定值。 */
    priceOf(id){ return PRICES[id]||0; }
  sell(itemId,nowMs){
    const it=itemOf(itemId); const price=this.priceOf(itemId);
    if(price<=0) return {ok:false,coins:0,zh:'这个不值钱，留着吧。',en:'Not worth selling — keep it.'};
    if(this.bagCount(itemId)<=0) return {ok:false,coins:0,zh:'背包里没有'+it.zh+'。',en:"You don't have any "+it.en+' in your bag.'};
    this.addItem(itemId,-1); this.bump(nowMs,'sell');
    return {ok:true,coins:price,zh:'你把'+it.zh+'卖给了镇上的杂货铺，换到 '+price+' 工分。',en:'You sell the '+it.en+' at the general store for '+price+' coins.'};
  }
  canCook(rec){ if(this.bagCount(rec.id)>0 && rec.id==='fish_soup') {} return rec.need.every(([id,n])=>this.bagCount(id)>=n); }
  cook(recId,nowMs){
    const rec=RECIPES.find(r=>r.id===recId); if(!rec) return {ok:false,zh:'没有这道菜。',en:'No such recipe.'};
    if(!rec.need.every(([id,n])=>this.bagCount(id)>=n)) return {ok:false,zh:'材料不够：需要 鲫鱼 ×1。',en:'Not enough ingredients — you need 1 crucian carp.'};
    rec.need.forEach(([id,n])=>this.addItem(id,-n));
    this.addItem(rec.id,1); this.bump(nowMs,'cook'); this.bump(nowMs,'cook_'+rec.id);
    return {ok:true,zh:'灶上的水咕嘟咕嘟响，一碗热腾腾的'+rec.zh+'出锅了。（'+rec.zh+' +1）',en:'The pot bubbles away — a hot bowl of '+rec.en+' is ready. ('+rec.en+' +1)'};
  }
  callParents(nowMs){
    if(this.cnt(nowMs,'call_parents')>=1) return {ok:false,zh:'今天已经给爸妈打过电话啦，他们让你早点睡。',en:"You've already called your parents today — they told you to sleep early."};
    this.bump(nowMs,'call_parents'); this.addItem('home_cooked',1);
    return {ok:true,zh:'电话那头妈妈问你吃没吃饭、钱够不够花，说给你寄了点家里的腊肉，让你分给同学。（家常菜 +1）',en:'Mum asks if you have eaten and whether you need money, and says she is sending some cured meat from home to share with friends. (Home-style dish +1)'};
  }
  confess(id,nowMs){
    const p=this.person(id); if(!p) return {zh:'……',en:'…'};
    p.lastPlayerTalk=nowMs; this.bump(nowMs,'talk_'+id);
    if(p.romance) return {zh:'我们不是已经在一起了吗？今天也想见你。',en:"Aren't we already together? I wanted to see you today too."};
    if((p.affinity||0)<60) return {zh:'再给我们一点时间吧——等我们更熟一点，我心里才有底。',en:"Give us a little more time — let's know each other better first."};
    p.romance=true; p.affinity=Math.min(100,p.affinity+5); this.dirty=true;
    this.addMem(p,'chat',this.playerName+'向我表白了，我答应了。',this.playerName+' confessed to me — I said yes.',['player','meet','likes'],9,nowMs);
    this.maybeReflect(p,nowMs);
    return {zh:'其实我也一直在等你这句话……那，以后请多指教啦。',en:"I've been waiting for you to say that… so, please take care of me from now on."};
  }
  dateNight(id,nowMs){
    const p=this.person(id); if(!p) return {zh:'……',en:'…'};
    if(!p.romance) return {zh:'我们好像还没到那一步呢。',en:"I don't think we're quite there yet."};
    if(this.cnt(nowMs,'date_'+id)>=1) return {zh:'今天已经约会过啦，明天再一起去咖啡馆吧。',en:"We've already had our date today — let's go to the café again tomorrow."};
    this.bump(nowMs,'date_'+id); p.lastPlayerTalk=nowMs; p.affinity=Math.min(100,p.affinity+4); this.dirty=true;
    this.addMem(p,'chat','我和'+this.playerName+'在广场约会，一起看了很久的晚霞。','I had a date with '+this.playerName+' on the plaza — we watched the sunset for a long time.',['player','plaza','likes'],8,nowMs);
    this.maybeReflect(p,nowMs);
    return {zh:'晚霞把广场染成橘色，我们并排坐在长椅上，谁也没说话，但都很开心。（好感 +4）',en:'Sunset painted the plaza orange; we sat side by side on the bench, silent but happy. (Affinity +4)'};
  }
  quests(nowMs){
    const d=this.dayEpoch(nowMs);
    const seed=Math.abs((d*2654435761)%2147483647);
    const tpls=['deliver','chat','focus','fish','read','flower'];
    const out=[];
    for(let k=0;k<3;k++){
      const tpl=tpls[((seed%6)+k*2)%6];
      const ag=this.people[(((Math.floor(seed/7)+k*5)%this.people.length)+this.people.length)%this.people.length];
      const qid='q'+d+'-'+tpl; const claimed=this.claimed.has(qid);
      let zh,en,target,prog,reward;
      if(tpl==='deliver'){ const ex=EXTRAS[ag.def.id]; const g=itemOf(ex.fav); target=1; prog=Math.min(1,this.cnt(nowMs,'gift_'+ag.def.id)); reward=12; zh='给'+ag.def.zh+'送一份TA喜欢的'+g.zh; en='Give '+ag.def.en+' a '+g.en+' they love'; }
      else if(tpl==='chat'){ target=2; prog=Math.min(2,this.cnt(nowMs,'talk_'+ag.def.id)); reward=10; zh='和'+ag.def.zh+'聊两次天'; en='Chat with '+ag.def.en+' twice'; }
      else if(tpl==='focus'){ target=25; prog=Math.min(25,this.cnt(nowMs,'focus_min')); reward=15; zh='专注满 25 分钟'; en='Focus for 25 minutes'; }
      else if(tpl==='fish'){ target=1; prog=Math.min(1,this.cnt(nowMs,'fish_good')); reward=8; zh='在池塘钓到一条鱼'; en='Catch a fish at the pond'; }
      else if(tpl==='read'){ target=1; prog=Math.min(1,this.cnt(nowMs,'read')); reward=6; zh='在图书馆读一次书'; en='Read once in the Library'; }
      else { target=1; prog=Math.min(1,this.cnt(nowMs,'flower')); reward=6; zh='在花圃采一次小野花'; en='Pick wildflowers once'; }
      out.push({id:qid,zh,en,progress:prog,target,reward,claimed,ready:prog>=target&&!claimed});
    }
    return out;
  }
  claimQuest(id,nowMs){
    const q=this.quests(nowMs).find(x=>x.id===id); if(!q||!q.ready) return 0;
    this.claimed.add(id); this.dirty=true; return q.reward;
  }
  saveState(){
    try{ if(this.store) this.store.save(this.serialize()); }catch(e){}
    this.dirty=false; this.lastSaveAt=this.clock();
  }
  saveIfDirty(){ if(this.dirty) this.saveState(); }
}

root.ZhaoxiTownAgents=TownAgents;
root.ZhaoxiTownAgentsData={SPOTS,AGENT_DEFS,ITEMS,EXTRAS,PRICES,RECIPES,CANTEEN_MENU,CAFE_MENU,MARKET,FOOD,DRINK,spotOf,locName,itemOf,priceOf:id=>PRICES[id]||0,affinityLevel,affinityLevelName};
})(typeof window!=='undefined'?window:globalThis);
