package redempt.betabarrels;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Rotation;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.Lootable;
import redempt.betabarrels.BarrelUseEvent.BarrelAction;
import redempt.redlib.blockdata.BlockDataManager;
import redempt.redlib.blockdata.DataBlock;
import redempt.redlib.itemutils.ItemUtils;
import redempt.redlib.misc.FormatUtils;
import redempt.redlib.misc.Task;

public class Barrel {
	
	private static final long SAVE_INTERVAL = 5 * 60 * 20;
	private static BlockDataManager manager;
	private static boolean askingPermission;
	
	public static void init() {
		BetaBarrels.plugin.getDataFolder().mkdirs();
		manager = BlockDataManager.createSQLite(BetaBarrels.plugin, BetaBarrels.plugin.getDataFolder().toPath().resolve("barrels.db"), true, true);
		manager.migrate();
		// Counts are otherwise only written when their chunk unloads, so a crash would lose hours of changes
		Task.syncRepeating(BetaBarrels.plugin, manager::save, SAVE_INTERVAL, SAVE_INTERVAL);
	}
	
	public static void save() {
		manager.saveAndClose();
	}
	
	public static Barrel getAt(Block block) {
		if (block.getType() != Material.BARREL) {
			return null;
		}
		DataBlock db = manager.getDataBlock(block);
		return new Barrel(db);
	}
	
	public static Barrel getBarrel(Inventory inventory) {
		InventoryHolder holder = inventory.getHolder();
		if (!(holder instanceof BlockState)) {
			return null;
		}
		return getAt(((BlockState) holder).getBlock());
	}
	
	private DataBlock db;
	
	private Barrel(DataBlock db) {
		this.db = db;
	}
	
	public int getCount() {
		Integer count = db.getInt("count");
		return count == null ? 0 : count;
	}
	
	public void setCount(int count) {
		db.set("count", count);
		if (count == 0) {
			setItem(null);
		}
		updateFrame();
	}
	
	public void setItem(ItemStack item) {
		if (item == null) {
			db.set("item", null);
			getInventory().clear();
			return;
		}
		item = item.clone();
		item.setAmount(1);
		Inventory inv = getInventory();
		inv.clear();
		inv.addItem(item);
		db.set("item", ItemUtils.toString(item));
		updateFrame();
	}
	
	public Inventory getInventory() {
		BlockState state = db.getBlock().getState();
		InventoryHolder holder = (InventoryHolder) state;
		return holder.getInventory();
	}
	
	public ItemStack getItem() {
		String prop = db.getString("item");
		if (prop == null) {
			return null;
		}
		// Older versions stored air when an empty barrel was clicked with an empty hand
		ItemStack item = ItemUtils.fromString(prop);
		return item.getType() == Material.AIR ? null : item;
	}
	
	public BlockFace getFace() {
		BlockData data = db.getBlock().getBlockData();
		Directional d = (Directional) data;
		return d.getFacing();
	}
	
	public ItemFrame getFrame() {
		BlockFace face = getFace();
		if (face == null) {
			return null;
		}
		Location loc = db.getBlock().getLocation();
		return loc.getWorld().getNearbyEntities(loc, 3, 3, 3, e -> e instanceof ItemFrame).stream().map(e -> (ItemFrame) e)
				.filter(i -> i.getLocation().getBlock().getRelative(i.getAttachedFace()).equals(db.getBlock()))
				.findFirst().orElse(null);
	}
	
	public void removeFrame() {
		ItemFrame frame = getFrame();
		if (frame != null) {
			frame.remove();
		}
	}
	
	public ItemFrame createFrame() {
		removeFrame();
		BlockFace face = getFace();
		Location loc = db.getBlock().getRelative(face).getLocation();
		// Force the facing before the frame is added: left to itself the server attaches it to
		// whichever neighbour can hold it, and getFrame() then never finds it
		ItemFrame frame = loc.getWorld().spawn(loc, ItemFrame.class, f -> {
			f.setFacingDirection(face, true);
			f.setVisible(false);
		});
		fillFrame(frame);
		return frame;
	}
	
	public void updateFrame() {
		ItemFrame frame = getFrame();
		if (frame == null) {
			createFrame();
			return;
		}
		fillFrame(frame);
	}
	
	// Must not look the frame up or create one, so creating can never recurse
	private void fillFrame(ItemFrame frame) {
		ItemStack item = getItem();
		int count = getCount();
		if (item == null || count == 0) {
			frame.setItem(null);
			return;
		}
		item = ItemUtils.setName(item, BetaBarrels.getDisplay(item, count));
		frame.setItem(item, false);
		frame.setRotation(Rotation.NONE);
		frame.setVisible(false);
	}
	
	// A barrel holding ordinary contents (or unrolled loot) is left to the game until it is emptied
	public boolean isVanilla() {
		if (getCount() > 0) {
			return false;
		}
		BlockState state = db.getBlock().getState();
		return ((Lootable) state).getLootTable() != null || !((InventoryHolder) state).getInventory().isEmpty();
	}
	
	public void interact(Player player, boolean left, boolean shift) {
		if (isVanilla()) {
			return;
		}
		if (!left && !shift) {
			insertStack(player);
			return;
		}
		if (!left) {
			insertAll(player);
			return;
		}
		if (!shift) {
			extractOne(player);
			return;
		}
		extractStack(player);
	}
	
	public void insertStack(Player player) {
		if (!fireEvent(player, BarrelAction.DEPOSIT_STACK)) {
			return;
		}
		ItemStack item = player.getInventory().getItemInMainHand();
		ItemStack held = getItem();
		if (item.getType() == Material.AIR) {
			tell(player, getCount() == 0 ? BetaBarrelsConfig.emptyMessage : BetaBarrelsConfig.contentsMessage);
			return;
		}
		if (held == null || getCount() == 0) {
			setItem(item);
			held = item;
		}
		if (!item.isSimilar(held)) {
			tell(player, BetaBarrelsConfig.wrongItemMessage);
			return;
		}
		setCount(getCount() + item.getAmount());
		player.getInventory().setItemInMainHand(null);
		tell(player, BetaBarrelsConfig.storedMessage);
	}
	
	public void insertAll(Player player) {
		if (!fireEvent(player, BarrelAction.DEPOSIT_ALL)) {
			return;
		}
		ItemStack item = player.getInventory().getItemInMainHand();
		ItemStack held = getItem();
		if (item.getType() == Material.AIR) {
			tell(player, getCount() == 0 ? BetaBarrelsConfig.emptyMessage : BetaBarrelsConfig.contentsMessage);
			return;
		}
		if (held == null || getCount() == 0) {
			setItem(item);
			held = item;
		}
		if (!item.isSimilar(held)) {
			tell(player, BetaBarrelsConfig.wrongItemMessage);
			return;
		}
		int count = ItemUtils.countAndRemove(player.getInventory(), item);
		setCount(getCount() + count);
		tell(player, BetaBarrelsConfig.storedMessage);
	}
	
	public void extractOne(Player player) {
		if (!fireEvent(player, BarrelAction.TAKE_ONE)) {
			return;
		}
		int count = getCount();
		ItemStack item = getItem();
		if (count <= 0 || item == null) {
			return;
		}
		setCount(count - 1);
		ItemUtils.give(player, item);
		tellTaken(player, item);
	}
	
	public void extractStack(Player player) {
		if (!fireEvent(player, BarrelAction.TAKE_STACK)) {
			return;
		}
		ItemStack item = getItem();
		if (item == null) {
			return;
		}
		int amount = item.getType().getMaxStackSize();
		int count = getCount();
		amount = Math.min(amount, count);
		if (amount == 0) {
			return;
		}
		setCount(count - amount);
		ItemUtils.give(player, item, amount);
		tellTaken(player, item);
	}
	
	// The barrel forgets its item once empty, so taking the last one has to be told what it was
	private void tellTaken(Player player, ItemStack item) {
		send(player, getCount() == 0 ? BetaBarrelsConfig.tookLastMessage : BetaBarrelsConfig.takenMessage, item);
	}
	
	private void tell(Player player, String message) {
		send(player, message, getItem());
	}
	
	// Action bar, because the item frame label is hidden when the barrel faces into a block
	private void send(Player player, String message, ItemStack item) {
		if (message.isEmpty()) {
			return;
		}
		message = ChatColor.translateAlternateColorCodes('&', message)
				.replace("%count%", FormatUtils.formatLargeInteger(getCount()))
				.replace("%item%", item == null ? "" : BetaBarrels.getItemName(item));
		player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(message));
	}
	
	// Claim plugins such as HuskClaims only look at right-clicks on containers, so left-clicks and
	// clicks on the label have to be asked about as one
	private boolean mayOpen(Player player) {
		PlayerInteractEvent question = new PlayerInteractEvent(player, Action.RIGHT_CLICK_BLOCK,
				player.getInventory().getItemInMainHand(), getBlock(), getFace(), EquipmentSlot.HAND);
		askingPermission = true;
		try {
			Bukkit.getPluginManager().callEvent(question);
		} finally {
			askingPermission = false;
		}
		return question.useInteractedBlock() != Event.Result.DENY;
	}
	
	/** Whether the current interact event is only our question, not a real click */
	public static boolean isAskingPermission() {
		return askingPermission;
	}
	
	private boolean fireEvent(Player player, BarrelAction action) {
		if (!mayOpen(player)) {
			return false;
		}
		Event event = new InventoryOpenEvent(new BarrelInventoryView(player, getInventory()));
		Bukkit.getPluginManager().callEvent(event);
		if (((Cancellable) event).isCancelled()) {
			return false;
		}
		event = new BarrelUseEvent(player, this, action);
		Bukkit.getPluginManager().callEvent(event);
		return !((Cancellable) event).isCancelled();
	}
	
	public Block getBlock() {
		return db.getBlock();
	}
	
}
