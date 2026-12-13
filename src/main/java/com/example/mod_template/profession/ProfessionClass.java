package com.example.mod_template.profession;

/**
 * One of the two specialisations of a profession.
 *
 * @param id          short id, unique inside its profession (used for lang keys and textures)
 * @param name        default (Ukrainian) display name
 * @param description default (Ukrainian) description
 * @param color       banner / wing colour, 0xRRGGBB
 * @param icon        placeholder item id
 */
public record ProfessionClass(String id, String name, String description, int color, String icon) {

    public String nameKey(Profession profession) {
        return "profession_class.mod_template." + profession.id() + "." + id;
    }

    public String descKey(Profession profession) {
        return nameKey(profession) + ".desc";
    }
}
