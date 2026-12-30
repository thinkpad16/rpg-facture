package com.example.mod_template.alchemy.ether;

import com.example.mod_template.ModTemplate;
import com.example.mod_template.alchemy.formula.ElixirEffects;
import com.example.mod_template.alchemy.formula.ElixirItem;
import com.example.mod_template.herb.HerbQuality;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

/** What the ethers bring into the game: a flask of each, the lamp that catches them, the elixir and the wisp itself. */
public final class EtherContent {

    private static final Map<Ether, Item> FLASKS = new EnumMap<>(Ether.class);
    public static ElixirItem ELIXIR;
    public static EtherLamp LAMP;
    public static EntityType<EtherWisp> WISP;

    /** A flask of ether: caught, never made; its stars go into the brew as a plant's do. */
    public static final class Flask extends Item {
        private final Ether ether;

        Flask(Ether ether, Properties properties) {
            super(properties);
            this.ether = ether;
        }

        public Ether ether() {
            return ether;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            HerbQuality q = HerbQuality.readFromStack(stack);
            lines.add(Component.translatable(q.translationKey()).withStyle(q.color()));
            lines.add(Component.translatable("tooltip.mod_template.ether.where." + ether.id()).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("tooltip.mod_template.ether.use").withStyle(ChatFormatting.DARK_GRAY));
            lines.add(Component.translatable(com.example.mod_template.alchemy.brew.Temper.of(ether).key()).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    private EtherContent() {
    }

    public static void init() {
        ElixirEffects.init();
        for (Ether e : Ether.values()) {
            FLASKS.put(e, Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("ether_" + e.id()), new Flask(e, new Item.Properties())));
        }
        ELIXIR = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("elixir"), new ElixirItem(new Item.Properties().stacksTo(16)));
        LAMP = Registry.register(BuiltInRegistries.ITEM, ModTemplate.id("ether_lamp"), new EtherLamp(new Item.Properties().stacksTo(1)));
        WISP = Registry.register(BuiltInRegistries.ENTITY_TYPE, ModTemplate.id("ether_wisp"),
            EntityType.Builder.<EtherWisp>of(EtherWisp::new, MobCategory.MISC).sized(0.5f, 0.5f).noSave().noSummon().fireImmune()
                .clientTrackingRange(6).updateInterval(2).build("ether_wisp"));
        SchoolPower.init();
        com.example.mod_template.alchemy.formula.Sparks.init();
        EtherWorld.init();
    }

    public static Item flask(Ether ether) {
        return FLASKS.get(ether);
    }

    public static ItemStack flask(Ether ether, int grade) {
        ItemStack out = new ItemStack(flask(ether));
        HerbQuality.writeToStack(out, HerbQuality.byLevel(grade));
        return out;
    }

    public static java.util.Collection<Item> flasks() {
        return FLASKS.values();
    }

    @Nullable
    public static Ether etherOf(ItemStack stack) {
        return stack.getItem() instanceof Flask f ? f.ether() : null;
    }

    /** The alchemist's level that opens an ether. */
    public static int level(Ether ether) {
        return ether.level();
    }
}
