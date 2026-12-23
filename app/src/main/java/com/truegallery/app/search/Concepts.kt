package com.truegallery.app.search

/**
 * Something the app knows how to look for. [prompts] is what the model compares pictures with;
 * [words] is what people may type for it, in English, Bangla or Bangla written with Latin letters.
 * Concepts that share a [family] often are right for the same picture, so they compete less.
 */
class Concept(
    val id: String,
    val bn: String,
    val family: String,
    val prompts: List<String>,
    val words: List<String>,
    /** Shown as a ready-made category on the search screen. */
    val category: Boolean = false,
) {
    val en: String get() = id.replaceFirstChar { it.uppercase() }
}

object Concepts {
    private fun c(
        id: String, bn: String, family: String, prompts: String, words: String, category: Boolean = false,
    ) = Concept(
        id, bn, family, prompts.split("|"),
        (words.split(",") + id + bn).map { it.trim() }.filter { it.isNotEmpty() }.distinct(), category,
    )

    val all: List<Concept> = listOf(
        // Paper and screens
        c("documents", "ডকুমেন্ট", "paper", "a scanned document|a photo of a paper with printed text|a page of a form", "document,doc,docs,paper,papers,form,কাগজ,কাগজপত্র,নথি,দলিল,ফর্ম,ডকুমেন্টস,kagoj,dolil", true),
        c("receipts", "রসিদ", "paper", "a photo of a receipt|a bill or an invoice", "receipt,bill,invoice,memo,রশিদ,বিল,মেমো,ক্যাশ মেমো,ইনভয়েস,rosid", true),
        c("id cards", "আইডি কার্ড", "paper", "a photo of an identity card|a driving license card", "id card,id,nid,এনআইডি,পরিচয়পত্র", true),
        c("handwriting", "হাতের লেখা", "paper", "a photo of handwritten notes|handwriting on notebook paper", "handwritten,notes,note,notebook,নোট,খাতা,হাতে লেখা,khata", true),
        c("books", "বই", "paper", "a photo of a book|a bookshelf full of books", "book,library,লাইব্রেরি,boi", true),
        c("screenshots", "স্ক্রিনশট", "paper", "a screenshot of a phone app|a screenshot of a chat conversation|a screenshot of a website", "screenshot,screen shot,chat,স্ক্রিন শট,চ্যাট", true),
        c("whiteboard", "হোয়াইটবোর্ড", "paper", "a photo of a whiteboard with writing|a chalkboard in a classroom", "whiteboard,blackboard,board,ব্ল্যাকবোর্ড,বোর্ড"),
        c("charts", "চার্ট", "paper", "a chart or a graph|a diagram", "chart,graph,diagram,গ্রাফ,ডায়াগ্রাম"),
        c("maps", "ম্যাপ", "paper", "a map", "map,মানচিত্র"),
        c("memes", "মিম", "paper", "a meme with text|a poster with large text", "meme"),
        c("qr codes", "কিউআর কোড", "paper", "a QR code|a barcode", "qr,qr code,barcode,কিউআর,বারকোড"),
        // Animals
        c("dogs", "কুকুর", "dog", "a photo of a dog|a puppy", "dog,puppy,doggy,কুত্তা,কুকুরছানা,kukur,kutta", true),
        c("cats", "বিড়াল", "cat", "a photo of a cat|a kitten", "cat,kitten,বেড়াল,বিলাই,বিড়ালছানা,biral,bilai", true),
        c("birds", "পাখি", "bird", "a photo of a bird|a bird on a branch", "bird,pakhi", true),
        c("cows", "গরু", "cow", "a photo of a cow|cattle in a field", "cow,cattle,bull,ox,ষাঁড়,গাভী,goru", true),
        c("goats", "ছাগল", "cow", "a photo of a goat", "goat,খাসি,chagol"),
        c("horses", "ঘোড়া", "cow", "a photo of a horse", "horse,ghora"),
        c("chickens", "মুরগি", "bird", "a photo of a chicken|a rooster", "chicken,hen,rooster,মোরগ,murgi"),
        c("fish", "মাছ", "fish", "a photo of a fish|an aquarium with fish", "fish,mach", true),
        c("insects", "পোকা", "insect", "a close-up photo of an insect|a butterfly", "insect,bug,পোকামাকড়,poka"),
        c("wild animals", "বন্য প্রাণী", "wild", "a wild animal|a photo of a lion, a tiger or an elephant|a monkey|an animal in a zoo", "wild animal,animal,animals,zoo,চিড়িয়াখানা,প্রাণী,পশু,জীবজন্তু,জন্তু"),
        // People
        c("selfies", "সেলফি", "people", "a selfie of a smiling person's face|people taking a selfie together", "selfie", true),
        c("group photos", "গ্রুপ ছবি", "people", "a group photo of many people|a group of friends posing", "group,group photo,friends,গ্রুপ,বন্ধু,বন্ধুরা,সবাই একসাথে", true),
        c("portraits", "মানুষ", "people", "a portrait of a person|a photo of a person standing", "person,people,portrait,মানুষ,লোক,পোর্ট্রেট,manush"),
        c("babies", "বাচ্চা", "people", "a photo of a baby|a photo of a small child", "baby,child,kid,kids,children,শিশু,ছোট বাচ্চা,bacca,baccha", true),
        c("wedding", "বিয়ে", "people", "a wedding ceremony|a bride and a groom", "wedding,weddings,marriage,বিয়ে বাড়ি,biye", true),
        c("birthday", "জন্মদিন", "people", "a birthday party with a cake|a birthday cake with candles", "birthday,birthdays,birthday party,jonmodin", true),
        c("crowd", "ভিড়", "people", "a large crowd of people|a concert or a festival", "crowd,crowds"),
        // Food
        c("food", "খাবার", "food", "a photo of food on a plate|a delicious meal", "food,foods,meal,dish,lunch,dinner,breakfast,খাওয়া,নাস্তা,রান্না,khabar", true),
        c("desserts", "মিষ্টি", "food", "a photo of a dessert|sweets or ice cream", "dessert,sweets,mishti"),
        c("fruits", "ফল", "food", "a photo of fruit|fresh vegetables", "fruit,ফলমূল"),
        c("drinks", "চা-কফি", "food", "a cup of tea or coffee|a glass with a drink", "drink,পানীয়"),
        // Places and nature
        c("flowers", "ফুল", "plant", "a photo of a flower|a close-up of a blossom", "flower,ful,phul", true),
        c("trees", "গাছ", "plant", "a photo of trees|a forest|green plants and leaves", "tree,plant,plants,forest,jungle,বন,জঙ্গল,গাছপালা,gach", true),
        c("sea", "সমুদ্র", "scene", "a beach by the sea|ocean waves", "beach,ocean,sea beach,সাগর,সৈকত,সমুদ্র সৈকত,কক্সবাজার,somudro", true),
        c("rivers", "নদী", "scene", "a river|a lake|a pond", "river,খাল,nodi"),
        c("mountains", "পাহাড়", "scene", "a photo of mountains|green hills", "mountain,hill,hills,পর্বত,পাহাড় পর্বত,pahar", true),
        c("sunset", "সূর্যাস্ত", "scene", "a sunset|a sunrise with an orange sky", "sunset,sunsets,sunrise,সূর্যোদয়", true),
        c("sky", "আকাশ", "scene", "a photo of the sky with clouds|a blue sky", "sky,cloud,clouds,মেঘ,akash"),
        c("night", "রাত", "scene", "a city at night with lights|the moon in a night sky", "night,রাতের,rat"),
        c("rain", "বৃষ্টি", "scene", "a rainy day|a street in the rain|lightning in a storm", "rain,rainy,bristi"),
        c("snow", "বরফ", "scene", "a snowy landscape|a snowflake", "snow,ice,তুষার,borof"),
        c("fields", "মাঠ", "scene", "a green field|a village landscape with rice fields", "field,village,grass,landscape,nature,গ্রাম,ধানক্ষেত,ঘাস,প্রকৃতি,gram,math", true),
        c("buildings", "বিল্ডিং", "place", "a tall building|a photo of architecture|a city skyline", "building,architecture,দালান,ভবন", true),
        c("mosques", "মসজিদ", "place", "a photo of a mosque", "mosque,masjid,mosjid"),
        c("streets", "রাস্তা", "place", "a street with traffic|a road", "street,road,traffic,সড়ক,জ্যাম,rasta"),
        c("rooms", "ঘর", "place", "the interior of a room|a living room with furniture|a bedroom", "room,interior,রুম,ghor"),
        // Things
        c("cars", "গাড়ি", "vehicle", "a photo of a car|a parked car", "car,vehicle,গাড়ী,প্রাইভেট কার,gari", true),
        c("motorcycles", "মোটরসাইকেল", "vehicle", "a photo of a motorcycle", "motorcycle,motorbike,bike,বাইক,হোন্ডা", true),
        c("rickshaws", "রিকশা", "vehicle", "a cycle rickshaw|an auto rickshaw", "rickshaw,রিক্সা"),
        c("buses", "বাস", "vehicle", "a photo of a bus", "bus"),
        c("boats", "নৌকা", "vehicle", "a photo of a boat", "boat,nouka"),
        c("planes", "বিমান", "vehicle", "a photo of an airplane", "plane,airplane,প্লেন,উড়োজাহাজ"),
        c("computers", "কম্পিউটার", "device", "a laptop computer on a desk|a computer monitor", "computer,laptop,ল্যাপটপ"),
        c("phones", "ফোন", "device", "a photo of a mobile phone|a smartphone", "phone,mobile,smartphone,মোবাইল"),
        c("clothes", "জামা", "wear", "a photo of clothes|clothes on a hanger", "clothes,cloth,clothing,কাপড়,পোশাক,jama"),
        c("shoes", "জুতা", "wear", "a photo of shoes|a pair of sneakers", "shoe,sneakers,sandals,স্যান্ডেল,juta"),
        c("jewelry", "গয়না", "wear", "a photo of jewelry", "jewelry,jewellery,গহনা"),
        c("sports", "খেলা", "sport", "people playing a sport|a football or a cricket match|a ball", "sport,sports,খেলাধুলা,khela", true),
        c("music", "গান-বাজনা", "music", "a musical instrument|a guitar or a piano", "musical instrument,music,বাদ্যযন্ত্র"),
        c("toys", "খেলনা", "toy", "a photo of a toy|a doll or a teddy bear", "toy"),
        c("drawings", "আঁকা ছবি", "art", "a drawing|a painting|a cartoon illustration", "drawing,painting,art,cartoon,sketch,আঁকা,পেইন্টিং,কার্টুন,আর্ট"),
        c("wallpapers", "ওয়ালপেপার", "art", "an abstract wallpaper with a colour gradient", "wallpaper,abstract,background"),
    )

    /**
     * Not searchable. They win over the concepts above when a picture shows nothing in particular,
     * which keeps such pictures out of the results.
     */
    val nothingSpecial = listOf(
        "a close-up photo of an object", "an object on a plain background", "a blurry dark photo", "a photo of a symbol",
    )

    /** Extra Bangla words that can be combined into a free-form English query. */
    val dictionary: Map<String, String> = """
        কাক=crow;টিয়া=parrot;কবুতর=pigeon;বাছুর=calf;ভেড়া=sheep;জেব্রা=zebra;হাঁস=duck;প্রজাপতি=butterfly;মশা=mosquito;বাঘ=tiger;সিংহ=lion;হাতি=elephant;বানর=monkey;হরিণ=deer
        কেক=cake;পার্টি=party;কনসার্ট=concert;মেলা=fair;উৎসব=festival;ভাত=rice;বিরিয়ানি=biryani;আইসক্রিম=ice cream;চকলেট=chocolate;আম=mango;কলা=banana;আপেল=apple;কাঁঠাল=jackfruit;সবজি=vegetables;চা=tea;কফি=coffee;জুস=juice;cha=tea
        গোলাপ=rose;সূর্যমুখী=sunflower;পাতা=leaf;বাগান=garden;পুকুর=pond;লেক=lake;ঝর্ণা=waterfall;সূর্য=sun;সন্ধ্যা=evening;চাঁদ=moon;তারা=stars;ঝড়=storm;বজ্রপাত=lightning;শহর=city;বাড়ি=house;bari=house;মন্দির=temple;গির্জা=church;অফিস=office;আসবাব=furniture
        সাইকেল=bicycle;সিএনজি=auto rickshaw;ট্রাক=truck;ট্রেন=train;জাহাজ=ship;লঞ্চ=ferry;এয়ারপোর্ট=airport;মনিটর=computer monitor;কীবোর্ড=keyboard;শার্ট=shirt;শাড়ি=saree;পাঞ্জাবি=punjabi kurta;ড্রেস=dress;ঘড়ি=watch;আংটি=ring;পুতুল=doll
        ফুটবল=football;ক্রিকেট=cricket;বল=ball;গিটার=guitar;পিয়ানো=piano;হারমোনিয়াম=harmonium;তবলা=tabla drum;বউ=bride;বর=groom;পাসপোর্ট=passport;কার্ড=card;পোস্টার=poster;ব্যানার=banner
        লাল=red;নীল=blue;সবুজ=green;হলুদ=yellow;কালো=black;সাদা=white;গোলাপি=pink;বেগুনি=purple;কমলা=orange;বাদামি=brown;ধূসর=grey
        lal=red;nil=blue;sobuj=green;holud=yellow;kalo=black;shada=white;sada=white
        বড়=big;ছোট=small;সুন্দর=beautiful;পুরনো=old;পুরানো=old;নতুন=new;রঙিন=colorful
        ছেলে=boy;মেয়ে=girl;পুরুষ=man;মহিলা=woman;নারী=woman;বুড়ো=old man;বৃদ্ধ=old man;ডাক্তার=doctor;পুলিশ=police officer;শিক্ষক=teacher;খেলোয়াড়=player
        টুপি=hat;চশমা=glasses;সানগ্লাস=sunglasses;ব্যাগ=bag;ছাতা=umbrella;টাকা=money;চাবি=key;কলম=pen;চেয়ার=chair;টেবিল=table;বিছানা=bed;সোফা=sofa;টিভি=television;ক্যামেরা=camera;ফ্যান=fan;বাতি=lamp;লাইট=light;বোতল=water bottle;গ্লাস=glass;প্লেট=plate;ওষুধ=medicine;হাসপাতাল=hospital;স্কুল=school;বিশ্ববিদ্যালয়=university;দোকান=shop;বাজার=market;রেস্টুরেন্ট=restaurant;হোটেল=hotel;পার্ক=park;সেতু=bridge;ব্রিজ=bridge;পতাকা=flag;আগুন=fire;আতশবাজি=fireworks;পানি=water;পাথর=rock;বালি=sand
        ডিম=egg;রুটি=bread;পিৎজা=pizza;পিজ্জা=pizza;বার্গার=burger;মাংস=meat;ইলিশ=hilsa fish;তরমুজ=watermelon;আনারস=pineapple;লিচু=lychee;পেয়ারা=guava;নারকেল=coconut;ডাব=green coconut
        সাপ=snake;ব্যাঙ=frog;ইঁদুর=mouse;খরগোশ=rabbit;মাকড়সা=spider;মৌমাছি=bee;পিঁপড়া=ant;কচ্ছপ=turtle;কুমির=crocodile;ভালুক=bear;পেঁচা=owl;ঈগল=eagle;ময়ূর=peacock;উট=camel
        হাসি=smiling person;হাসছে=smiling person;কান্না=crying person;নাচ=dancing;দৌড়=running;সাঁতার=swimming;ঘুম=sleeping;পড়া=reading;নামাজ=people praying;ইফতার=iftar meal;ঈদ=eid celebration;পূজা=puja celebration;ভ্রমণ=travel
        হাত=hand;চোখ=eye;মুখ=face;চুল=hair;পা=foot;দাড়ি=beard
        উপরে=on;ভিতরে=inside;সাথে=with;পাশে=next to
    """.lines().flatMap { it.split(';') }.mapNotNull { pair ->
        pair.trim().split('=').takeIf { it.size == 2 }?.let { it[0].trim() to it[1].trim() }
    }.toMap()
}
