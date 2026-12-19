package qr.content;

import java.util.List;

public record BrandProfile(
    String name,
    String description,
    String about,
    String street,
    String postalCode,
    String city,
    String place,
    String phone,
    List<Hour> hours,
    List<MenuLink> menus,
    List<MenuGroup> groups,
    List<String> facts,
    List<Link> links,
    Long revision) {

  public record Hour(String label, List<Integer> days, String open, String close) {}

  public record MenuLink(String title, String detail, String href) {}

  public record MenuGroup(String id, String title, String note, List<Dish> items) {}

  public record Dish(String id, String name, String detail, String price) {}

  public record Link(String label, String href) {}
}
