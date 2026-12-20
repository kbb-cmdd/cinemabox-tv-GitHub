package tv.cinemabox.app;

public class Film {
    public final String id;
    public final String title;
    public final String year;
    public final String description;
    public final String licenseUrl;

    public Film(String id, String title, String year, String description, String licenseUrl) {
        this.id = id == null ? "" : id;
        this.title = title == null || title.trim().isEmpty() ? "Без названия" : title;
        this.year = year == null ? "" : year;
        this.description = description == null ? "" : description;
        this.licenseUrl = licenseUrl == null ? "" : licenseUrl;
    }
}
