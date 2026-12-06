package com.axell.voidclient.client.gui.dashboard;

import com.axell.voidclient.client.meteor.systems.modules.Categories;
import com.axell.voidclient.client.meteor.systems.modules.Category;

/**
 * Sidebar categories of the dashboard. Void's own pages and the modules share the same list,
 * so a category shows both (see {@link VoidDashboardScreen#TABS} and {@link ModuleListView}).
 */
enum NavCategory {
	FAVORITES("Favorites", null),
	COMBAT("Combat", Categories.Combat),
	PLAYER("Player", Categories.Player),
	MOVEMENT("Movement", Categories.Movement),
	RENDER("Render", Categories.Render),
	WORLD("World", Categories.World),
	MISC("Misc", Categories.Misc),
	/** Meteor HUD: element list, global HUD settings and the drag editor (ModuleListView#hudPanel). */
	HUD("HUD", null),
	/** Meteor account manager (ModuleListView#accountsPanel). */
	ACCOUNTS("Accounts", null),
	/** Baritone settings when Baritone is installed (ModuleListView#baritonePanel). */
	BARITONE("Baritone", null);

	final String label;
	/** Module category shown in this entry, null for {@link #FAVORITES}, {@link #HUD}, {@link #ACCOUNTS} and {@link #BARITONE}. */
	final Category modules;

	NavCategory(String label, Category modules) {
		this.label = label;
		this.modules = modules;
	}

	static NavCategory byName(String name) {
		for (NavCategory c : values()) {
			if (c.name().equalsIgnoreCase(name)) return c;
		}
		return COMBAT;
	}
}
