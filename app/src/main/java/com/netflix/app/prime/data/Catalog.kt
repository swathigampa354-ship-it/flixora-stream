package com.netflix.app.prime.data

enum class Kind { Movie, Series }

data class Episode(
    val season: Int,
    val number: Int,
    val title: String,
    val minutes: Int,
    val synopsis: String,
    val videoUrl: String,
    val airDate: String,
)

data class Season(val number: Int, val episodes: List<Episode>)

data class Title(
    val id: String,
    val name: String,
    val kind: Kind,
    val year: Int,
    val maturity: String,
    val minutes: Int,
    val rating: Double,
    val genres: List<String>,
    val synopsis: String,
    val c1: Long,
    val c2: Long,
    val motif: Int,
    val original: Boolean,
    val videoUrl: String,
    val cast: List<String>,
    val director: String,
    val seasons: List<Season> = emptyList(),
    val progress: Float? = null,
    /** Corner tag shown on posters, e.g. "TRENDING". */
    val tag: String? = null,
    /** Rank line shown in green next to the tag, e.g. "#4 in India". */
    val rank: String? = null,
    /** Real artwork from the provider; empty keeps the generated placeholder art. */
    val poster: String = "",
    val backdrop: String = "",
    /** Transparent title logo the site draws over the hero banner. */
    val logo: String = "",
    /** Episode the continue-watching card resumes (0 when unknown). */
    val resumeSeason: Int = 0,
    val resumeEpisode: Int = 0,
) {
    val durationLabel: String
        get() = if (kind == Kind.Movie) "${minutes / 60} h ${minutes % 60} min"
        else "${seasons.size} Season" + if (seasons.size > 1) "s" else ""
}

enum class RailStyle { Landscape, Portrait, Top10, Continue }

data class Rail(val title: String, val style: RailStyle, val items: List<Title>)

/** Dummy catalog: all titles, art and text are invented. Videos are public test streams. */
object Catalog {
    // Public test streams (Creative Commons films / vendor test content). HLS, played via media3-exoplayer-hls.
    private val videos = listOf(
        "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
        "https://demo.unified-streaming.com/k8s/features/stable/video/tears-of-steel/tears-of-steel.ism/.m3u8",
        "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8",
    )

    private val actors = listOf(
        "Aria Castellan", "Dev Malhotra", "Noor Haddad", "Felix Brandt", "Mira Okafor", "Kenji Arata",
        "Leona Vance", "Rohan Iyer", "Sofia Marquez", "Theo Lindqvist", "Zara Khan", "Owen Mercer",
        "Ishaan Rao", "Camille Duret", "Jonah Pike", "Priya Nair",
    )
    private val directors = listOf(
        "Elena Varga", "Marcus Hale", "Anjali Menon", "Tomas Riedel", "Grace Whitfield", "Vikram Sethi",
    )
    private val epTitles = listOf(
        "Pilot", "The Arrival", "Low Tide", "Crossing Lines", "Static", "The Long Night", "Paper Trail",
        "Undercurrent", "Fault Lines", "Homecoming", "Signals", "Burn", "The Ledger", "Glasshouse",
        "Afterglow", "Endgame", "Blind Spot", "North Star",
    )
    private val epSynopses = listOf(
        "An unexpected visitor forces old secrets into the open.",
        "A risky plan goes sideways and alliances begin to crack.",
        "With time running out, a hard choice divides the group.",
        "A clue from the past points somewhere no one wants to look.",
        "Pressure builds as a rival makes a bold move in the open.",
        "Everything changes after one long, sleepless night.",
    )

    private var counter = 0

    private fun make(
        name: String,
        kind: Kind,
        year: Int,
        genres: List<String>,
        c1: Long,
        c2: Long,
        synopsis: String,
        rating: Double,
        maturity: String = "U/A 13+",
        minutes: Int = 118,
        original: Boolean = false,
        seasons: Int = 0,
        progress: Float? = null,
    ): Title {
        val i = counter++
        val fmt = java.time.format.DateTimeFormatter.ofPattern("MMMM d, yyyy", java.util.Locale.ENGLISH)
        val seasonList = (1..seasons).map { s ->
            Season(s, (1..(6 + (i + s) % 3)).map { e ->
                Episode(
                    season = s,
                    number = e,
                    title = epTitles[(i * 3 + s * 5 + e) % epTitles.size],
                    minutes = 38 + (i + e * 7) % 20,
                    synopsis = epSynopses[(i + s + e) % epSynopses.size],
                    videoUrl = videos[(i + s + e) % videos.size],
                    airDate = java.time.LocalDate.of(year - seasons + s, 1 + (i % 9), 3).plusWeeks(e.toLong()).format(fmt),
                )
            })
        }
        return Title(
            id = "t$i",
            name = name,
            kind = kind,
            year = year,
            maturity = maturity,
            minutes = minutes,
            rating = rating,
            genres = genres,
            synopsis = synopsis,
            c1 = c1,
            c2 = c2,
            motif = i % 6,
            original = original,
            videoUrl = videos[i % videos.size],
            cast = (0 until 4).map { actors[(i * 5 + it * 3) % actors.size] },
            director = directors[i % directors.size],
            seasons = seasonList,
            progress = progress,
            tag = when {
                kind == Kind.Movie && year >= 2025 -> "NEW MOVIE"
                kind == Kind.Series && year >= 2025 -> if (i % 2 == 0) "NEW SEASON" else "NEW EPISODE"
                rating >= 8.2 -> "TRENDING"
                else -> null
            },
            rank = if (rating >= 7.9) {
                val n = 1 + (i * 7) % 9
                if (i % 2 == 0) "#$n in India" else "#$n in ${genres.first().lowercase()} " + if (kind == Kind.Movie) "movies" else "TV shows"
            } else null,
        )
    }

    val titles: List<Title> = listOf(
        make("Midnight Harbor", Kind.Series, 2025, listOf("Crime", "Drama"), 0xFF0F2A4A, 0xFF5B1E3C,
            "A dockside detective and a reformed smuggler uncover a network that runs every ship in the city.",
            8.4, "A 16+", original = true, seasons = 3, progress = 0.42f),
        make("The Last Horizon", Kind.Movie, 2025, listOf("Sci-Fi", "Drama"), 0xFF1B1140, 0xFFE0703A,
            "The final crew of a failing space station must choose between rescue and the discovery of a lifetime.",
            8.1, minutes = 132, original = true),
        make("Echoes of Neon", Kind.Series, 2024, listOf("Sci-Fi", "Thriller"), 0xFF2B0A3D, 0xFF00A7C4,
            "In a city that never powers down, a memory courier carries one memory too many.",
            8.6, "A 16+", original = true, seasons = 2),
        make("Red Desert Run", Kind.Movie, 2023, listOf("Action", "Thriller"), 0xFF5A1406, 0xFFE8A23A,
            "Three drivers, one stolen convoy and four hundred miles of open desert.",
            7.4, minutes = 109, progress = 0.65f),
        make("Starfall Academy", Kind.Series, 2025, listOf("Fantasy", "Teen"), 0xFF13224F, 0xFF8E5CF0,
            "Students at a hidden school learn that the stars they study are watching back.",
            7.9, original = true, seasons = 2),
        make("Paper Kingdoms", Kind.Movie, 2022, listOf("Drama", "Family"), 0xFF3A2A12, 0xFFD9B26F,
            "A struggling print shop becomes the heart of a neighbourhood fighting to stay together.",
            7.7, "U", minutes = 104),
        make("Hollow Creek", Kind.Series, 2023, listOf("Horror", "Mystery"), 0xFF0E1A12, 0xFF4C6B3A,
            "Every autumn a small town forgets one of its residents. This year it's the sheriff.",
            8.0, "A 18+", seasons = 2, progress = 0.18f),
        make("Velocity", Kind.Movie, 2024, listOf("Action"), 0xFF0A1C2E, 0xFFE23B3B,
            "A retired racer is pulled into one last high-speed heist across three borders.",
            6.9, minutes = 101),
        make("The Glass Orchard", Kind.Movie, 2021, listOf("Romance", "Drama"), 0xFF2E1530, 0xFFF2A1B4,
            "Two rival glassblowers spend one summer learning that fragile things can last.",
            7.5, minutes = 115),
        make("Silver Line", Kind.Series, 2022, listOf("Drama"), 0xFF1C2630, 0xFFB8C4D0,
            "The lives of commuters on a night train intertwine over a single season.",
            7.8, seasons = 1),
        make("Second Sun", Kind.Movie, 2025, listOf("Sci-Fi", "Adventure"), 0xFF3B1A00, 0xFFFFC24A,
            "When a second sun appears in the sky, a scientist races to explain it before panic does.",
            7.2, minutes = 124, original = true),
        make("Northbound", Kind.Series, 2024, listOf("Adventure", "Documentary"), 0xFF0B2A33, 0xFF7FD1C7,
            "Six strangers travel from the equator to the Arctic using only local transport.",
            8.3, "U", seasons = 1, original = true),
        make("Kingdom of Salt", Kind.Movie, 2020, listOf("Fantasy", "Adventure"), 0xFF26323F, 0xFFE6E0D0,
            "An exiled princess crosses the great salt flats to reclaim a throne built on a lie.",
            7.3, minutes = 141),
        make("The Quiet Signal", Kind.Series, 2025, listOf("Mystery", "Thriller"), 0xFF0D1320, 0xFF3E7BFA,
            "A radio operator on a remote island picks up a broadcast from a ship lost forty years ago.",
            8.7, "A 16+", seasons = 1, original = true),
        make("Wildcard", Kind.Movie, 2023, listOf("Comedy", "Crime"), 0xFF143D1E, 0xFFF4D03F,
            "A clumsy card dealer is mistaken for the world's best con artist.",
            6.8, minutes = 97),
        make("Undertow", Kind.Series, 2021, listOf("Crime", "Thriller"), 0xFF06202A, 0xFF1E8C9E,
            "A coast guard captain's search for a missing diver drags her into a smuggling war.",
            7.9, "A 16+", seasons = 2),
        make("Lantern Street", Kind.Movie, 2022, listOf("Comedy", "Romance"), 0xFF3D1F05, 0xFFFF9D3C,
            "A food-stall owner and a food critic fall for each other during the festival of lights.",
            7.1, minutes = 106),
        make("Monsoon Diaries", Kind.Series, 2024, listOf("Comedy", "Romance"), 0xFF10324A, 0xFF66C2FF,
            "Five flatmates, one leaky roof and a monsoon season that changes everything.",
            7.6, seasons = 2, progress = 0.75f),
        make("Iron Monsoon", Kind.Movie, 2024, listOf("Action", "War"), 0xFF262626, 0xFFB5651D,
            "A rescue unit has one night to evacuate a city cut off by a storm and an invading army.",
            7.0, "A 16+", minutes = 128),
        make("Frontier Ward", Kind.Series, 2023, listOf("Drama"), 0xFF0F2E2A, 0xFFE9F5F2,
            "Doctors at an understaffed border hospital fight for patients and for each other.",
            8.2, seasons = 3),
        make("The Night Courier", Kind.Movie, 2021, listOf("Thriller", "Crime"), 0xFF120E1E, 0xFFC03A6B,
            "A bike courier with a perfect memory witnesses a crime she can't forget.",
            7.4, "A 16+", minutes = 99),
        make("Little Big Chef", Kind.Movie, 2023, listOf("Comedy", "Family", "Kids"), 0xFF3A1036, 0xFFFFB86B,
            "An eleven-year-old enters a grown-up cooking contest with her grandmother's recipe book.",
            7.0, "U", minutes = 92),
        make("Ghost Market", Kind.Series, 2025, listOf("Horror", "Fantasy"), 0xFF1A0B0B, 0xFF9E2A2B,
            "A night market appears only to those who have lost something. Its prices are steep.",
            7.7, "A 18+", seasons = 1),
        make("Office of Small Miracles", Kind.Series, 2022, listOf("Comedy"), 0xFF2A2A10, 0xFF9CCC65,
            "A tiny government department grants one wish per day, if you fill in the right form.",
            8.0, "U/A 7+", seasons = 2),
    )

    fun byId(id: String): Title = titles.first { it.id == id }

    private fun List<Title>.filterKind(kind: Kind?) = if (kind == null) this else filter { it.kind == kind }
    private fun genre(vararg g: String) = titles.filter { t -> t.genres.any { it in g } }

    fun hero(kind: Kind?): List<Title> =
        (titles.filter { it.original } + titles.filter { it.rating >= 8.0 }).distinct().filterKind(kind).take(6)

    fun homeRails(kind: Kind?, withContinue: Boolean = true): List<Rail> = listOfNotNull(
        if (withContinue) Rail("Continue watching", RailStyle.Continue, titles.filter { it.progress != null }) else null,
        Rail("Drama TV", RailStyle.Portrait, genre("Drama").filter { it.kind == Kind.Series }),
        Rail("Mystery and thriller TV", RailStyle.Portrait, genre("Thriller", "Mystery", "Crime", "Horror").filter { it.kind == Kind.Series }),
        Rail("Top 10 in India", RailStyle.Top10, titles.sortedByDescending { it.rating }.take(10)),
        Rail("Action and adventure movies", RailStyle.Portrait, genre("Action", "Adventure", "War").filter { it.kind == Kind.Movie }),
        Rail("Prime Originals", RailStyle.Landscape, titles.filter { it.original }),
        Rail("Comedy", RailStyle.Portrait, genre("Comedy")),
        Rail("Sci-fi and fantasy", RailStyle.Portrait, genre("Sci-Fi", "Fantasy")),
        Rail("Recommended movies", RailStyle.Landscape, titles.filter { it.kind == Kind.Movie }.sortedBy { (it.name.length * 7) % 11 }),
    ).map { it.copy(items = it.items.filterKind(kind)) }.filter { it.items.isNotEmpty() }

    /** Genre tiles on the Search page -> catalog genres they match. */
    val searchGenres = listOf(
        "Kids" to listOf("Kids", "Family"),
        "Action and adventure" to listOf("Action", "Adventure", "War"),
        "Comedy" to listOf("Comedy"),
        "Documentary" to listOf("Documentary"),
        "Horror" to listOf("Horror"),
        "Drama" to listOf("Drama"),
        "Mystery and thrillers" to listOf("Mystery", "Thriller", "Crime"),
        "Romance" to listOf("Romance"),
        "Fantasy" to listOf("Fantasy"),
        "Science fiction" to listOf("Sci-Fi"),
        "Historical" to listOf("War"),
        "Anime" to listOf("Teen"),
    )

    fun byGenres(g: List<String>) = titles.filter { t -> t.genres.any { it in g } }

    val collections = listOf(
        "Recently added TV" to { titles.filter { it.kind == Kind.Series }.sortedByDescending { it.year } },
        "Find videos to download" to { titles },
        "Award winners" to { titles.filter { it.rating >= 8.0 } },
        "4K UHD" to { titles.filter { it.original || it.year >= 2024 } },
    )

    val genres = listOf(
        "Action" to (0xFF5A1406 to 0xFFE23B3B), "Comedy" to (0xFF143D1E to 0xFFF4D03F),
        "Drama" to (0xFF1C2630 to 0xFF7FA1C0), "Sci-Fi" to (0xFF1B1140 to 0xFF8E5CF0),
        "Thriller" to (0xFF120E1E to 0xFFC03A6B), "Romance" to (0xFF2E1530 to 0xFFF2A1B4),
        "Horror" to (0xFF1A0B0B to 0xFF9E2A2B), "Kids" to (0xFF3A1036 to 0xFFFFB86B),
        "Documentary" to (0xFF0B2A33 to 0xFF7FD1C7), "Fantasy" to (0xFF13224F to 0xFF5C8BF0),
    )

    fun related(t: Title): List<Title> =
        titles.filter { it.id != t.id && it.genres.any { g -> g in t.genres } }.ifEmpty { titles.take(6) }

    fun search(q: String): List<Title> {
        val s = q.trim().lowercase()
        if (s.isEmpty()) return emptyList()
        return titles.filter { t ->
            t.name.lowercase().contains(s) || t.genres.any { it.lowercase().contains(s) } ||
                t.cast.any { it.lowercase().contains(s) }
        }
    }
}
