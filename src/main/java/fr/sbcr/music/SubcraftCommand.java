package fr.sbcr.music;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import fr.sbcr.Subcraft;

/** /subcraft vinyl morceau, pour les opérateurs. */
public final class SubcraftCommand {
	private static final DynamicCommandExceptionType UNKNOWN = new DynamicCommandExceptionType(
			track -> Component.translatable("commands.subcraft.vinyl.unknown", track));

	private SubcraftCommand() {
	}

	public static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("subcraft")
				.requires(source -> source.hasPermission(2))
				.then(Commands.literal("vinyl").then(Commands.argument("morceau", StringArgumentType.word())
						.suggests((context, builder) -> SharedSuggestionProvider.suggest(context.getSource().registryAccess()
								.registryOrThrow(Track.REGISTRY).keySet().stream().map(ResourceLocation::getPath), builder))
						.executes(SubcraftCommand::give)))));
	}

	private static int give(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		String name = StringArgumentType.getString(context, "morceau");
		ServerPlayer player = context.getSource().getPlayerOrException();
		ResourceLocation id = ResourceLocation.tryBuild(Subcraft.MOD_ID, name);

		if (Tracks.get(id).isEmpty()) {
			throw UNKNOWN.create(name);
		}

		ItemStack stack = VinylItem.of(id);
		Component label = stack.getDisplayName();
		player.getInventory().placeItemBackInInventory(stack);
		context.getSource().sendSuccess(() -> Component.translatable("commands.subcraft.vinyl.success", label, player.getDisplayName()), true);
		return 1;
	}
}
