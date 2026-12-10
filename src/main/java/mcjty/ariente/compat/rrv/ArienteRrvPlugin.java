package mcjty.ariente.compat.rrv;

import cc.cassian.rrv.api.ReliableRecipeViewerClientPlugin;
import cc.cassian.rrv.api.client.RecipeScreenContext;
import cc.cassian.rrv.api.recipe.ItemView;
import cc.cassian.rrv.api.recipe.ReliableClientRecipe;
import cc.cassian.rrv.api.recipe.SlotPlacementDefinition;
import cc.cassian.rrv.client.recipe.ClientRecipeManager;
import cc.cassian.rrv.common.recipe.inventory.SlotContent;
import mcjty.ariente.Ariente;
import mcjty.ariente.blocks.purifier.PurifierTile;
import mcjty.ariente.config.PowerConfiguration;
import mcjty.ariente.items.BlueprintItem;
import mcjty.ariente.recipes.BlueprintExchangeRecipe;
import mcjty.ariente.recipes.BlueprintRecipeRegistry;
import mcjty.ariente.recipes.ConstructorRecipe;
import mcjty.ariente.recipes.PurifierRecipes;
import mcjty.ariente.recipes.PurifyingRecipe;
import mcjty.ariente.setup.Registration;
import mcjty.lib.compat.rrv.RrvCompatibility;
import mcjty.lib.compat.rrv.RrvRecipeType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.stream.IntStream;

public class ArienteRrvPlugin implements ReliableRecipeViewerClientPlugin {

    @Override
    public void onIntegrationInitialize() {
        if (!RrvCompatibility.isSupported()) {
            return;
        }
        var blueprint = Registration.BLUEPRINT.get();
        ItemView.addItemCheck((first, second) -> !first.is(blueprint) || !second.is(blueprint)
                || (BlueprintExchangeRecipe.isPreview(first) == BlueprintExchangeRecipe.isPreview(second)
                && ItemStack.isSameItemSameComponents(BlueprintItem.getDestination(first), BlueprintItem.getDestination(second))));
        ItemView.addClientRecipeProvider(recipes -> {
            var constructor = Registration.CONSTRUCTOR.get();
            var constructorType = new RrvRecipeType(Identifier.fromNamespaceAndPath(Ariente.MODID, "constructor"),
                    Component.translatable("jei.ariente.constructor"), 128, 62, constructor,
                    List.of(constructor, Registration.AUTO_CONSTRUCTOR.get()));
            BlueprintRecipeRegistry.getRecipes().forEach(recipe -> recipes.add(new ConstructorDisplay(constructorType, recipe)));

            int tubes = PowerConfiguration.PURIFIER_MAX_TUBES.get();
            var tube = Registration.PURIFIER_TUBE.get();
            var purifierType = new RrvRecipeType(Identifier.fromNamespaceAndPath(Ariente.MODID, "purifying"),
                    Component.translatable("jei.ariente.purifying"), 170, 22 + 22 * tubes, tube,
                    List.of(tube, Registration.PURIFIER_START.get(), Registration.PURIFIER_FINISH.get()));
            var explicit = ClientRecipeManager.INSTANCE.getRecipesForType(BlueprintRecipeRegistry.PURIFYING.get()).stream()
                    .map(holder -> new PurifyingRecipe(holder.id().identifier(), holder.value().ingredient(), holder.value().result())).toList();
            PurifierRecipes.withAutomaticRecipes(explicit).forEach(recipe -> recipes.add(new PurifierDisplay(purifierType, recipe, tubes)));
        });
    }

    private record ConstructorDisplay(RrvRecipeType type, Identifier id, List<SlotContent> ingredients,
                                      SlotContent blueprint, SlotContent result) implements ReliableClientRecipe {

        private ConstructorDisplay(RrvRecipeType type, ConstructorRecipe recipe) {
            this(type, Identifier.fromNamespaceAndPath(Ariente.MODID, "/constructor/" + recipe.getId().getNamespace() + "/" + recipe.getId().getPath()),
                    recipe.getIngredientList().stream().map(SlotContent::of).toList(),
                    SlotContent.of(BlueprintItem.makeBluePrint(recipe.getDestination())), SlotContent.of(recipe.getDestination()));
        }

        @Override
        public RrvRecipeType getType() {
            return type;
        }

        @Override
        public Identifier getId() {
            return id;
        }

        @Override
        public List<SlotContent> getIngredients() {
            return ingredients;
        }

        @Override
        public List<SlotContent> getResults() {
            return List.of(result);
        }

        @Override
        public void addSlots(SlotPlacementDefinition builder) {
            for (int i = 0; i < ingredients.size(); i++) {
                builder.addItemSlot(ingredients.get(i), 6 + i / 3 * 18, 5 + i % 3 * 18).addDefaultSlotBackground();
            }
            builder.addItemSlot(blueprint, 101, 5).addDefaultSlotBackground()
                    .addAdditionalStackModifier((stack, tooltip) -> tooltip.add(Component.translatable("jei.ariente.blueprint_required")));
            builder.addItemSlot(result, 101, 41).addDefaultSlotBackground();
        }
    }

    private record PurifierDisplay(RrvRecipeType type, Identifier id, SlotContent input,
                                   List<SlotContent> outputs) implements ReliableClientRecipe {

        private PurifierDisplay(RrvRecipeType type, PurifyingRecipe recipe, int tubes) {
            this(type, recipe.id(), SlotContent.of(recipe.ingredient()), IntStream.rangeClosed(1, tubes)
                    .mapToObj(count -> SlotContent.of(recipe.result().copyWithCount(PurifierTile.yieldForTubes(count)))).toList());
        }

        @Override
        public RrvRecipeType getType() {
            return type;
        }

        @Override
        public Identifier getId() {
            return id;
        }

        @Override
        public List<SlotContent> getIngredients() {
            return List.of(input);
        }

        @Override
        public List<SlotContent> getResults() {
            return outputs;
        }

        @Override
        public void addSlots(SlotPlacementDefinition builder) {
            builder.addItemSlot(input, 5, 20).addDefaultSlotBackground();
            for (int i = 0; i < outputs.size(); i++) {
                int count = i + 1;
                builder.addItemSlot(outputs.get(i), 148, 18 + i * 22).addDefaultSlotBackground()
                        .addAdditionalStackModifier((stack, tooltip) -> tooltip.add(Component.translatable("jei.ariente.purifying_cost", count,
                                count * PowerConfiguration.PURIFIER_TICKS_PER_TUBE.get() / 20.0,
                                (long) count * PowerConfiguration.PURIFIER_POWER_PER_TUBE.get())));
            }
        }

        @Override
        public void renderRecipe(RecipeScreenContext context) {
            context.guiGraphics().text(context.font(), Component.translatable("jei.ariente.purifying_header"), 30, 2, 0xff404040, false);
            for (int i = 0; i < outputs.size(); i++) {
                int count = i + 1;
                context.guiGraphics().text(context.font(), Component.translatable("jei.ariente.purifying_row", count,
                        count * PowerConfiguration.PURIFIER_TICKS_PER_TUBE.get() / 20.0), 30, 22 + i * 22, 0xff404040, false);
            }
        }
    }
}
