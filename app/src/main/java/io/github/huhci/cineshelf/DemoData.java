package io.github.huhci.cineshelf;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Sample library, lists and trending titles shown in demo mode. */
public final class DemoData {

    private static final String IMG = "https://image.tmdb.org/t/p/w500/";

    private DemoData() {
    }

    public static LibraryData create() {
        LibraryData d = new LibraryData();
        d.demo = true;
        d.username = "demo";
        d.userSlug = "demo";
        d.savedAt = System.currentTimeMillis();

        d.movies.add(movie(101, "interstellar-2014", text("星际穿越", "Interstellar"), 2014, 169, 2,
                "2026-11-08T14:20:00.000Z", 8.7, "gEU2QniE6E77NI6lCU6MxlNBvIx.jpg",
                genres("science-fiction", "adventure", "drama"),
                text("近未来地球沙尘暴肆虐，前 NASA 宇航员库珀为了拯救人类，穿越虫洞前往遥远星系寻找新的家园。",
                        "In a dust ravaged near future, former NASA pilot Cooper travels through a wormhole to find a new home for humanity.")));
        d.movies.add(movie(102, "inception-2010", text("盗梦空间", "Inception"), 2010, 148, 1,
                "2026-10-21T20:05:00.000Z", 8.8, "oYuLEt3zVCKq57qu2F8dT7NIa6f.jpg",
                genres("science-fiction", "mystery", "action"),
                text("造梦师柯布带领团队潜入目标的梦境深处，试图植入一个念头，却在层层梦境中迷失了现实与虚幻的边界。",
                        "A team of dream thieves attempts to plant an idea deep inside a target's mind, where layers of dreams blur reality.")));
        d.movies.add(movie(103, "dune-part-two-2024", text("沙丘2", "Dune: Part Two"), 2024, 166, 1,
                "2026-09-14T19:30:00.000Z", 8.5, "1pdfLvkbY9ohJlCjQH2CZjjYVvJ.jpg",
                genres("science-fiction", "adventure", "drama"),
                text("保罗·厄崔迪与契妮、弗雷曼人并肩作战，在复仇与预言之间抉择，踏上成为救世主的道路。",
                        "Paul Atreides joins Chani and the Fremen while choosing between revenge, prophecy and the path to becoming a savior.")));
        d.movies.add(movie(104, "spirited-away-2001", text("千与千寻", "Spirited Away"), 2001, 125, 3,
                "2026-08-02T10:15:00.000Z", 8.6, "39wmItIWsg5sZMyRUHLkWBcuVCM.jpg",
                genres("animation", "fantasy", "family"),
                text("十岁少女千寻误入神灵世界，为了救回变成猪的父母，她在汤屋工作并逐渐学会勇敢与成长。",
                        "Ten year old Chihiro enters a world of spirits and works in a bathhouse to save her parents and find her courage.")));
        d.movies.add(movie(105, "shawshank-redemption-1994", text("肖申克的救赎", "The Shawshank Redemption"), 1994, 142, 1,
                "2026-07-19T22:40:00.000Z", 9.3, "9cqNxx0GxF0bflZmeSMuL5tnGzr.jpg",
                genres("drama", "crime"),
                text("银行家安迪被冤入狱，在高墙之内他始终保持希望，用二十年的时间完成了一场不可思议的自我救赎。",
                        "A banker imprisoned for a crime he did not commit holds on to hope and builds an extraordinary redemption over twenty years.")));
        d.movies.add(movie(106, "oppenheimer-2023", text("奥本海默", "Oppenheimer"), 2023, 181, 1,
                "2026-06-15T18:00:00.000Z", 8.6, "8Gxv8gSFCU0XGDykEGv7zR1n2ua.jpg",
                genres("drama", "history"),
                text("“原子弹之父”罗伯特·奥本海默领导曼哈顿计划改变世界格局，也从此背负起科学伦理的沉重代价。",
                        "J. Robert Oppenheimer leads the Manhattan Project, changing the world while carrying the burden of scientific responsibility.")));
        d.movies.add(movie(107, "zootopia-2016", text("疯狂动物城", "Zootopia"), 2016, 108, 2,
                "2026-05-01T15:25:00.000Z", 8.0, "hlK0e0wAQ3VLuJcsfIYPvb4JVud.jpg",
                genres("animation", "comedy", "adventure"),
                text("兔子朱迪成为动物城第一位兔子警官，与狐狸尼克搭档，揭开了一桩关乎整座城市的失踪案。",
                        "Rookie rabbit officer Judy Hopps teams up with fox Nick Wilde to solve a disappearance that threatens the whole city.")));

        d.shows.add(show(201, "breaking-bad", text("绝命毒师", "Breaking Bad"), 2008, 47, 64, 62, 5, 62,
                "2026-04-12T21:10:00.000Z", 9.5, "ggFHVNu6YYI5L9pCfOacjizRGt.jpg", "AMC", "ended",
                genres("drama", "crime", "thriller"),
                text("高中化学老师沃尔特·怀特被诊断出肺癌后，与昔日学生杰西联手制造冰毒，一步步滑向罪恶深渊。",
                        "After a cancer diagnosis, chemistry teacher Walter White joins his former student Jesse to make meth and slips into crime.")));
        d.shows.add(show(202, "the-last-of-us", text("最后生还者", "The Last of Us"), 2023, 55, 18, 16, 2, 16,
                "2026-03-22T20:30:00.000Z", 8.7, "uKvVjHNqB5VmOrdxqAt2F7J78ED.jpg", "HBO", "returning series",
                genres("drama", "science-fiction", "thriller"),
                text("真菌病毒摧毁文明二十年后，乔尔护送对感染免疫的少女艾莉横穿美国，两人在旅途中建立起父女般的羁绊。",
                        "Twenty years after a fungal outbreak destroys civilization, Joel escorts Ellie across the United States and they form a family bond.")));
        d.shows.add(show(203, "dark-2017", text("暗黑", "Dark"), 2017, 60, 26, 26, 3, 26,
                "2026-02-18T23:00:00.000Z", 8.8, "apbrbWs8M9lyOpJYU5WXrpFbk1Z.jpg", "Netflix", "ended",
                genres("science-fiction", "mystery", "drama"),
                text("德国小镇温登接连发生儿童失踪案，四个家庭、三代人的秘密与跨越百年的时间循环逐渐浮出水面。",
                        "When children vanish from the German town of Winden, secrets across four families and three generations reveal a century spanning time loop.")));
        d.shows.add(show(204, "game-of-thrones", text("权力的游戏", "Game of Thrones"), 2011, 57, 74, 73, 8, 73,
                "2026-01-09T22:15:00.000Z", 9.2, "1XS1oqL89opfnbLl8WnZY1O1uJx.jpg", "HBO", "ended",
                genres("drama", "fantasy", "adventure"),
                text("维斯特洛七大王国的贵族家族为铁王座明争暗斗，而绝境长城之外，古老的威胁正在苏醒。",
                        "Noble families fight for the Iron Throne across Westeros while an ancient threat awakens beyond the Wall.")));
        d.shows.add(show(205, "stranger-things", text("怪奇物语", "Stranger Things"), 2016, 55, 34, 34, 4, 34,
                "2025-12-28T19:45:00.000Z", 8.9, "49WJfeN0moxb9IPfGn8AIqMGskD.jpg", "Netflix", "returning series",
                genres("science-fiction", "mystery", "thriller"),
                text("印第安纳州小镇霍金斯，一群孩子意外打开了通往“颠倒世界”的大门，从此卷入超自然事件与政府阴谋。",
                        "In Hawkins, Indiana, a group of children opens a gate to the Upside Down and becomes caught in supernatural events and a government conspiracy.")));
        return d;
    }

    public static ListsData createLists() {
        LibraryData base = create();
        ListsData d = new ListsData();
        d.demo = true;
        d.savedAt = base.savedAt;

        addCopy(d.favorites, base.movies.get(0), 0);
        addCopy(d.favorites, base.movies.get(1), 0);
        addCopy(d.favorites, base.movies.get(3), 0);
        addCopy(d.favorites, base.shows.get(0), 0);
        addCopy(d.favorites, base.shows.get(3), 0);

        addCopy(d.watchlist, base.movies.get(2), 0);
        addCopy(d.watchlist, base.movies.get(4), 0);
        addCopy(d.watchlist, base.movies.get(5), 0);
        addCopy(d.watchlist, base.shows.get(1), 0);
        addCopy(d.watchlist, base.shows.get(2), 0);
        addCopy(d.watchlist, base.shows.get(4), 0);

        List<MediaItem> trending = new ArrayList<>();
        long[] baseWatchers = {5200, 4800, 4400, 4100, 3800, 3500, 3300,
                5600, 5000, 4000, 3700, 3400};
        for (int i = 0; i < base.movies.size(); i++) {
            addCopy(trending, base.movies.get(i), baseWatchers[i]);
        }
        for (int i = 0; i < base.shows.size(); i++) {
            addCopy(trending, base.shows.get(i), baseWatchers[base.movies.size() + i]);
        }
        trending.add(extra(301, true, text("奥德赛", "The Odyssey"), 2026, 172, 8.4,
                genres("adventure", "history"), "",
                text("特洛伊战争结束后，奥德修斯踏上漫长而危险的归乡之旅。",
                        "After the Trojan War, Odysseus begins a long and dangerous journey home."), 3900));
        trending.add(extra(302, true, text("沙丘：救世主", "Dune: Messiah"), 2027, 165, 8.6,
                genres("science-fiction", "adventure"), "",
                text("保罗登上皇位十二年后，一场更大的风暴正在帝国深处酝酿。",
                        "Twelve years after Paul takes the throne, a greater storm gathers in the heart of the empire."), 3600));
        trending.add(extra(401, false, text("人生切割术", "Severance"), 2022, 48, 9.0,
                genres("science-fiction", "mystery"), "Apple TV+",
                text("卢蒙公司的员工接受手术，将工作记忆与私人生活彻底分离，直到裂痕悄然出现。",
                        "Employees at Lumon undergo a procedure separating work memories from their private lives until cracks begin to show."), 3500));
        trending.add(extra(303, true, text("蜘蛛侠：崭新的一天", "Spider-Man: Brand New Day"), 2026, 128, 8.2,
                genres("action", "science-fiction"), "",
                text("彼得·帕克在无人记得他的世界里重新出发，直面新的威胁。",
                        "Peter Parker starts over in a world where no one remembers him and faces a new threat."), 3100));
        trending.add(extra(402, false, text("白莲花度假村", "The White Lotus"), 2021, 60, 8.3,
                genres("drama", "comedy"), "HBO",
                text("风景如画的高端度假村里，富有的客人们在一周假期中逐渐暴露出各自的秘密。",
                        "At a picturesque luxury resort, wealthy guests gradually reveal their secrets over a weeklong vacation."), 3000));
        trending.add(extra(304, true, text("阿凡达3：火与烬", "Avatar: Fire and Ash"), 2025, 195, 8.1,
                genres("science-fiction", "adventure"), "",
                text("潘多拉星球上，纳美人与天空人的冲突蔓延至灰烬部族。",
                        "On Pandora, the conflict between the Na'vi and the sky people reaches the Ash People."), 2800));
        trending.add(extra(403, false, text("星期三", "Wednesday"), 2022, 50, 8.1,
                genres("comedy", "fantasy"), "Netflix",
                text("星期三·亚当斯转入奈弗莫尔学院，一边调查小镇谜案，一边应付校园生活。",
                        "Wednesday Addams enrolls at Nevermore Academy, investigating a mystery while navigating school life."), 2700));
        trending.add(extra(305, true, text("疯狂动物城2", "Zootopia 2"), 2025, 108, 8.3,
                genres("animation", "comedy"), "",
                text("朱迪与尼克再次搭档，追踪一条神秘的爬行动物线索。",
                        "Judy and Nick team up again to follow a mysterious reptile clue."), 2500));
        trending.add(extra(404, false, text("安多", "Andor"), 2022, 50, 9.1,
                genres("science-fiction", "thriller"), "Disney+",
                text("反抗军间谍卡西安·安多卷入帝国与义军之间日益升级的斗争。",
                        "Rebel spy Cassian Andor is drawn into the escalating struggle between the Empire and the rebellion."), 2400));
        trending.add(extra(306, true, text("哪吒之魔童闹海", "Ne Zha 2"), 2025, 144, 8.5,
                genres("animation", "fantasy"), "",
                text("天劫之后，哪吒与敖丙的灵魂得以保留，却面临肉身消散的危机。",
                        "After a heavenly trial, Ne Zha and Ao Bing keep their souls but face the danger of losing their bodies."), 2200));
        trending.add(extra(405, false, text("熊家餐馆", "The Bear"), 2022, 32, 8.7,
                genres("drama", "comedy"), "Hulu",
                text("天才主厨回到家乡接手混乱的家族三明治店，与伙伴们重建厨房秩序。",
                        "A brilliant chef returns home to run his chaotic family sandwich shop and rebuild its kitchen with his crew."), 2100));
        trending.add(extra(307, true, text("碟中谍8：最终清算", "Mission: Impossible - The Final Reckoning"), 2025, 170, 7.8,
                genres("action", "thriller"), "",
                text("伊森·亨特与 IMF 小队迎来与失控人工智能的终极对决。",
                        "Ethan Hunt and the IMF team face a final confrontation with a rogue artificial intelligence."), 1900));
        trending.add(extra(406, false, text("匹兹堡医护前线", "The Pitt"), 2025, 50, 8.8,
                genres("drama"), "HBO",
                text("匹兹堡一家急诊室里，医护人员在高压轮班中争分夺秒地抢救生命。",
                        "In a Pittsburgh emergency room, medical workers race to save lives during a high pressure shift."), 1800));
        trending.add(extra(308, true, text("魔法坏女巫2", "Wicked: For Good"), 2025, 137, 7.6,
                genres("fantasy", "music"), "",
                text("艾芙芭与格琳达的友谊在奥兹国的风暴中迎来最终考验。",
                        "Elphaba and Glinda's friendship faces its final test in the storm gathering over Oz."), 1600));
        trending.add(extra(407, false, text("怪奇物语 第五季", "Stranger Things: Season 5"), 2025, 55, 8.9,
                genres("science-fiction", "mystery"), "Netflix",
                text("霍金斯迎来最终决战，孩子们必须彻底关上颠倒世界的大门。",
                        "Hawkins faces its final battle as the friends must close the gate to the Upside Down for good."), 1500));
        trending.add(extra(309, true, text("F1：狂飙飞车", "F1"), 2025, 155, 8.0,
                genres("action", "drama"), "",
                text("退役多年的车手重返赛道，带领一支濒临解散的车队挑战极限。",
                        "A retired driver returns to the track to lead a struggling team and challenge the limits of racing."), 1300));
        trending.add(extra(408, false, text("和平使者", "Peacemaker"), 2022, 42, 8.4,
                genres("action", "comedy"), "HBO",
                text("自称“和平使者”的杀手被迫执行任务，同时与自己的童年阴影和解。",
                        "A killer who calls himself Peacemaker is forced into a mission while confronting his childhood scars."), 1200));
        trending.add(extra(409, false, text("幕府将军", "Shogun"), 2024, 60, 8.6,
                genres("drama", "history"), "FX",
                text("英国领航员漂泊到日本，被卷入大名之间的权力斗争。",
                        "An English navigator stranded in Japan becomes caught in a power struggle among rival lords."), 1000));

        Collections.sort(trending, new Comparator<MediaItem>() {
            @Override
            public int compare(MediaItem a, MediaItem b) {
                return Long.compare(b.watchers, a.watchers);
            }
        });
        d.trending.addAll(trending);
        return d;
    }

    private static String text(String chinese, String english) {
        return I18n.chinese() ? chinese : english;
    }

    private static String[] genres(String... keys) {
        return keys;
    }

    private static void addCopy(List<MediaItem> out, MediaItem source, long watchers) {
        MediaItem copy = MediaItem.fromJson(source.toJson());
        copy.watchers = watchers;
        out.add(copy);
    }

    private static MediaItem extra(long id, boolean movie, String title, int year, int runtime,
                                   double rating, String[] genres, String network, String overview,
                                   long watchers) {
        MediaItem m = new MediaItem();
        m.type = movie ? MediaItem.TYPE_MOVIE : MediaItem.TYPE_SHOW;
        m.traktId = id;
        m.slug = "demo-" + id;
        m.title = title;
        m.year = year;
        m.runtime = runtime;
        m.rating = rating;
        m.watchers = watchers;
        m.network = network;
        m.status = movie ? "released" : "returning series";
        m.overview = overview;
        m.genres.addAll(Arrays.asList(genres));
        m.posterPath = "";
        m.detailLoaded = true;
        return m;
    }

    private static MediaItem movie(long id, String slug, String title, int year, int runtime, int plays,
                                   String lastWatchedAt, double rating, String poster, String[] genres,
                                   String overview) {
        MediaItem m = new MediaItem();
        m.type = MediaItem.TYPE_MOVIE;
        m.traktId = id;
        m.slug = slug;
        m.title = title;
        m.year = year;
        m.runtime = runtime;
        m.plays = plays;
        m.lastWatchedAt = lastWatchedAt;
        m.rating = rating;
        m.posterPath = poster.startsWith("http") ? poster : IMG + poster;
        m.genres.addAll(Arrays.asList(genres));
        m.overview = overview;
        m.detailLoaded = true;
        return m;
    }

    private static MediaItem show(long id, String slug, String title, int year, int runtime, int plays,
                                  int episodesWatched, int seasonsWatched, int airedEpisodes,
                                  String lastWatchedAt, double rating, String poster, String network,
                                  String status, String[] genres, String overview) {
        MediaItem s = new MediaItem();
        s.type = MediaItem.TYPE_SHOW;
        s.traktId = id;
        s.slug = slug;
        s.title = title;
        s.year = year;
        s.runtime = runtime;
        s.plays = plays;
        s.episodesWatched = episodesWatched;
        s.seasonsWatched = seasonsWatched;
        s.airedEpisodes = airedEpisodes;
        s.lastWatchedAt = lastWatchedAt;
        s.rating = rating;
        s.posterPath = poster.startsWith("http") ? poster : IMG + poster;
        s.network = network;
        s.status = status;
        s.genres.addAll(Arrays.asList(genres));
        s.overview = overview;
        s.detailLoaded = true;
        return s;
    }
}
