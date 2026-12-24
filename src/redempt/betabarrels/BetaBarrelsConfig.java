package redempt.betabarrels;

import redempt.redlib.config.annotations.Comment;

public class BetaBarrelsConfig {

	@Comment("If enabled, barrels will drop themselves rather than the items they contain when broken")
	@Comment("Otherwise, barrels will drop all of the items in them, which may cause lag")
	public static boolean barrelDropSelf = true;
	
	@Comment("Action bar messages shown when a barrel is clicked. %count% is the number stored after the click,")
	@Comment("%item% is the item's name. Set a message to '' to turn it off")
	public static String emptyMessage = "&7Empty barrel. Right-click it holding an item to store it";
	public static String contentsMessage = "&f%count%x %item% &7- left-click to take 1, shift + left-click to take a stack";
	public static String storedMessage = "&aStored. &f%count%x %item%";
	public static String wrongItemMessage = "&cThis barrel holds %item% &7(%count% stored)";
	public static String takenMessage = "&f%count%x %item% &7left";
	public static String tookLastMessage = "&7Barrel is now empty";

}
