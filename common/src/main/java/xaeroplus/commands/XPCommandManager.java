package xaeroplus.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.network.chat.Component;
import xaero.common.minimap.waypoints.Waypoint;
import xaero.hud.minimap.BuiltInHudModules;
import xaero.hud.minimap.waypoint.WaypointColor;
import xaero.hud.minimap.waypoint.set.WaypointSet;
import xaeroplus.Globals;
import xaeroplus.XaeroPlus;
import xaeroplus.feature.extensions.SyncedWaypoint;
import xaeroplus.feature.pathtasks.PathTasks;
import xaeroplus.feature.waypoint.LandmarkManager;
import xaeroplus.feature.waypoint.WaypointAPI;
import xaeroplus.mixin.client.AccessorWaypointSet;
import xaeroplus.module.ModuleManager;
import xaeroplus.module.impl.Drawing;
import xaeroplus.module.impl.HardcodedPaths;
import xaeroplus.module.impl.Pearls;
import xaeroplus.module.impl.SpawnPoint;
import xaeroplus.module.impl.TickTaskExecutor;
import xaeroplus.settings.Settings;
import xaeroplus.util.AtlasWaypointImport;
import xaeroplus.util.DataFolderResolveUtil;

public class XPCommandManager {

    private XPCommandManager() {}

    static LiteralArgumentBuilder<XPClientCommandSource> literal(String name) {
        return LiteralArgumentBuilder.literal(name);
    }

    static <T> RequiredArgumentBuilder<XPClientCommandSource, T> argument(String name, ArgumentType<T> type) {
        return RequiredArgumentBuilder.argument(name, type);
    }

    public static void registerCommands(CommandDispatcher<XPClientCommandSource> dispatcher, CommandBuildContext context) {
        dispatcher.register(
            literal("xaeroDataDir").executes(c -> {
                c.getSource().xaeroplus$sendSuccess(DataFolderResolveUtil.getCurrentDataDirPath());
                return 1;
            })
        );
        dispatcher.register(
            literal("xaeroWaypointDir").executes(c -> {
                c.getSource().xaeroplus$sendSuccess(DataFolderResolveUtil.getCurrentWaypointDataDirPath());
                return 1;
            })
        );

        // Teleport to lobby coordinates
        dispatcher.register(
            literal("lobby").executes(c -> {
                TickTaskExecutor.INSTANCE.submit(() -> {
                    var mc = Minecraft.getInstance();
                    if (mc != null && mc.player != null && mc.player.connection != null) {
                        // Use a server command to ensure movement is authoritative
                        mc.player.connection.sendCommand("tp -564 71 867");
                        c.getSource().xaeroplus$sendSuccess(Component.literal("Teleported to lobby."));
                    } else {
                        c.getSource().xaeroplus$sendFailure(Component.literal("Player not available."));
                    }
                });
                return 1;
            })
        );
        dispatcher.register(
            literal("xaero2b2tAtlasImport").executes(c -> {
                c.getSource().xaeroplus$sendSuccess(Component.literal("Atlas import started..."));
                AtlasWaypointImport.importAtlasWaypoints().whenCompleteAsync(
                    (addedCount, e) -> {
                        if (e != null) {
                            XaeroPlus.LOGGER.error("Atlas import failed", e);
                            c.getSource().xaeroplus$sendFailure(Component.literal("Atlas import failed! Check log for details."));
                        } else {
                            c.getSource().xaeroplus$sendSuccess(Component.literal(addedCount + " waypoints imported to the \"atlas\" waypoint set!"));
                            var session = BuiltInHudModules.MINIMAP.getCurrentSession();
                            boolean allSetsEnabled = session.getModMain().getSettings().renderAllSets;
                            boolean isAtlasSetActive = Optional.ofNullable(WaypointAPI.getCurrentWaypointSet())
                                .map(WaypointSet::getName)
                                .filter(n -> n.equals("atlas"))
                                .isPresent();
                            if (!allSetsEnabled && !isAtlasSetActive) {
                                c
                                    .getSource()
                                    .xaeroplus$sendSuccess(
                                        Component.literal("To see the waypoints, enable rendering all waypoint sets or switch to the \"atlas\" set.")
                                    );
                            }
                        }
                        c.getSource().xaeroplus$sendSuccess(Component.literal("Atlas Import Complete!"));
                    },
                    TickTaskExecutor.INSTANCE
                );
                return 1;
            })
        );
        dispatcher.register(
            literal("xaeroplus:clearDrawings").executes(c -> {
                TickTaskExecutor.INSTANCE.submit(() -> {
                    ModuleManager.getModule(Drawing.class).clearAll();
                    c.getSource().xaeroplus$sendSuccess(Component.literal("All Drawings cleared!"));
                });
                return 1;
            })
        );
        dispatcher.register(
            literal("xaeroplus:resetDrawOrder").executes(c -> {
                TickTaskExecutor.INSTANCE.submit(() -> {
                    Settings.REGISTRY.drawOrderSetting.setValue("");
                    c.getSource().xaeroplus$sendSuccess(Component.literal("Draw order reset!"));
                });
                return 1;
            })
        );
        dispatcher.register(
            literal("xaeroplus:clearSpawnPoints").executes(c -> {
                TickTaskExecutor.INSTANCE.submit(() -> {
                    ModuleManager.getModule(SpawnPoint.class).getLoadedSpawnPositions().clear();
                    ModuleManager.getModule(SpawnPoint.class).saveRespawnPoints();
                    c.getSource().xaeroplus$sendSuccess(Component.literal("All spawn points cleared!"));
                });
                return 1;
            })
        );
        dispatcher.register(
            literal("xaeroplus:clearPearls").executes(c -> {
                TickTaskExecutor.INSTANCE.submit(() -> {
                    ModuleManager.getModule(Pearls.class).getLoadedPearls().clear();
                    ModuleManager.getModule(Pearls.class).savePearls();
                    c.getSource().xaeroplus$sendSuccess(Component.literal("All pearls cleared!"));
                });
                return 1;
            })
        );

        // Change waypoint color by name across all sets in current container: /wpcolor <color> <name with spaces>
        dispatcher.register(
            literal("wpcolor").then(
                argument("color", com.mojang.brigadier.arguments.StringArgumentType.word()).then(
                    argument("name", com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(c -> {
                        String colorArg = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "color");
                        String nameArg = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "name");
                        TickTaskExecutor.INSTANCE.submit(() -> {
                            WaypointColor wpColor;
                            try {
                                wpColor = WaypointColor.valueOf(colorArg.toUpperCase());
                            } catch (IllegalArgumentException e) {
                                c
                                    .getSource()
                                    .xaeroplus$sendFailure(
                                        Component.literal("Invalid color '" + colorArg + "'. Use enum names like RED, BLUE, GREEN, YELLOW, WHITE.")
                                    );
                                return;
                            }

                            final int[] changed = { 0 };
                            WaypointAPI.forEachWaypointSetInAllMinimapWorlds(set -> {
                                var list = ((AccessorWaypointSet) set).getList();
                                for (int i = 0; i < list.size(); i++) {
                                    Waypoint wp = list.get(i);
                                    if (wp.getName().equals(nameArg)) {
                                        // replace with same waypoint but different color
                                        SyncedWaypoint replacement = new SyncedWaypoint(
                                            wp.getX(),
                                            wp.getY(),
                                            wp.getZ(),
                                            wp.getName(),
                                            wp.getInitials(),
                                            wpColor,
                                            wp.getPurpose(),
                                            wp.isTemporary(),
                                            wp.isYIncluded()
                                        );
                                        list.set(i, replacement);
                                        changed[0]++;
                                    }
                                }
                            });

                            if (changed[0] > 0) {
                                c
                                    .getSource()
                                    .xaeroplus$sendSuccess(
                                        Component.literal("Changed color of " + changed[0] + " waypoint(s) named '" + nameArg + "' to " + wpColor + ".")
                                    );
                            } else {
                                c.getSource().xaeroplus$sendFailure(Component.literal("No waypoint found with name '" + nameArg + "'."));
                            }
                        });
                        return 1;
                    })
                )
            )
        );

        // Animate a waypoint color briefly: WHITE -> 1s -> ORIG -> 1s -> WHITE -> 1s -> ORIG
        dispatcher.register(
            literal("wpanimate").then(
                argument("name", com.mojang.brigadier.arguments.StringArgumentType.greedyString()).executes(c -> {
                    String nameArg = com.mojang.brigadier.arguments.StringArgumentType.getString(c, "name");
                    TickTaskExecutor.INSTANCE.submit(() -> {
                        class Entry {

                            final WaypointSet set;
                            final int index;
                            final WaypointColor original;

                            Entry(WaypointSet s, int i, WaypointColor o) {
                                set = s;
                                index = i;
                                original = o;
                            }
                        }
                        List<Entry> targets = new ArrayList<>();

                        // Collect matches and set to WHITE now
                        WaypointAPI.forEachWaypointSetInAllMinimapWorlds(set -> {
                            var list = ((AccessorWaypointSet) set).getList();
                            for (int i = 0; i < list.size(); i++) {
                                Waypoint wp = list.get(i);
                                if (wp.getName().equals(nameArg)) {
                                    targets.add(new Entry(set, i, wp.getWaypointColor()));
                                    SyncedWaypoint replacement = new SyncedWaypoint(
                                        wp.getX(),
                                        wp.getY(),
                                        wp.getZ(),
                                        wp.getName(),
                                        wp.getInitials(),
                                        WaypointColor.WHITE,
                                        wp.getPurpose(),
                                        wp.isTemporary(),
                                        wp.isYIncluded()
                                    );
                                    list.set(i, replacement);
                                }
                            }
                        });

                        if (targets.isEmpty()) {
                            c.getSource().xaeroplus$sendFailure(Component.literal("No waypoint found with name '" + nameArg + "'."));
                            return;
                        }
                        c.getSource().xaeroplus$sendSuccess(Component.literal("Animating " + targets.size() + " waypoint(s) named '" + nameArg + "'."));

                        // Blink three times with 0.5s intervals: start WHITE, then ORIG, WHITE, ORIG, WHITE, ORIG
                        new Thread(
                            () -> {
                                try {
                                    final long delayMs = 500L;
                                    for (int blink = 0; blink < 3; blink++) {
                                        // Switch to ORIGINAL after 0.5s
                                        Thread.sleep(delayMs);
                                        TickTaskExecutor.INSTANCE.submit(() -> {
                                            for (Entry e : targets) {
                                                var list = ((AccessorWaypointSet) e.set).getList();
                                                int idx = e.index;
                                                if (idx < 0 || idx >= list.size() || !list.get(idx).getName().equals(nameArg)) {
                                                    idx = -1;
                                                    for (int i = 0; i < list.size(); i++) {
                                                        if (list.get(i).getName().equals(nameArg)) {
                                                            idx = i;
                                                            break;
                                                        }
                                                    }
                                                }
                                                if (idx >= 0) {
                                                    Waypoint wp = list.get(idx);
                                                    SyncedWaypoint restored = new SyncedWaypoint(
                                                        wp.getX(),
                                                        wp.getY(),
                                                        wp.getZ(),
                                                        wp.getName(),
                                                        wp.getInitials(),
                                                        e.original,
                                                        wp.getPurpose(),
                                                        wp.isTemporary(),
                                                        wp.isYIncluded()
                                                    );
                                                    list.set(idx, restored);
                                                }
                                            }
                                        }).join();

                                        // Switch back to WHITE after another 0.5s (except after the last iteration)
                                        if (blink < 2) {
                                            Thread.sleep(delayMs);
                                            TickTaskExecutor.INSTANCE.submit(() -> {
                                                for (Entry e : targets) {
                                                    var list = ((AccessorWaypointSet) e.set).getList();
                                                    int idx = e.index;
                                                    if (idx < 0 || idx >= list.size() || !list.get(idx).getName().equals(nameArg)) {
                                                        idx = -1;
                                                        for (int i = 0; i < list.size(); i++) {
                                                            if (list.get(i).getName().equals(nameArg)) {
                                                                idx = i;
                                                                break;
                                                            }
                                                        }
                                                    }
                                                    if (idx >= 0) {
                                                        Waypoint wp = list.get(idx);
                                                        SyncedWaypoint whiteAgain = new SyncedWaypoint(
                                                            wp.getX(),
                                                            wp.getY(),
                                                            wp.getZ(),
                                                            wp.getName(),
                                                            wp.getInitials(),
                                                            WaypointColor.WHITE,
                                                            wp.getPurpose(),
                                                            wp.isTemporary(),
                                                            wp.isYIncluded()
                                                        );
                                                        list.set(idx, whiteAgain);
                                                    }
                                                }
                                            }).join();
                                        }
                                    }
                                } catch (InterruptedException ignored) {}
                            },
                            "wpanimate-restore"
                        )
                            .start();
                    });
                    return 1;
                })
            )
        );

        // Load hardcoded paths from config: /paths <id> -> loads <config>/xaeroplus-paths/path<id>.json
        dispatcher.register(
            literal("paths")
                .then(
                    argument("id", IntegerArgumentType.integer(0)).executes(c -> {
                        int id = IntegerArgumentType.getInteger(c, "id");
                        TickTaskExecutor.INSTANCE.submit(() -> {
                            var mod = ModuleManager.getModule(HardcodedPaths.class);
                            boolean ok = mod.loadPathById(id);
                            if (ok) {
                                // halve the line width for this path render
                                mod.setLineWidth(mod.getDefaultLineWidth() / 2.0f);
                                c.getSource().xaeroplus$sendSuccess(Component.literal("Loaded path" + id + ".json and refreshed rendering."));
                            } else {
                                c
                                    .getSource()
                                    .xaeroplus$sendFailure(
                                        Component.literal(
                                            "Failed to load path" + id + ".json. Ensure it exists under config/xaeroplus-paths/ and format is valid."
                                        )
                                    );
                            }
                        });
                        return 1;
                    })
                )
                .then(
                    literal("clear").executes(c -> {
                        TickTaskExecutor.INSTANCE.submit(() -> {
                            var mod = ModuleManager.getModule(HardcodedPaths.class);
                            mod.clearPath();
                            c.getSource().xaeroplus$sendSuccess(Component.literal("Cleared current path and refreshed rendering."));
                        });
                        return 1;
                    })
                )
        );

        // Landmarks commands: /landmarks <id> loads <config>/xaeroplus-landmarks/landmarks<ID>.json
        dispatcher.register(
            literal("landmarks")
                .then(
                    argument("id", IntegerArgumentType.integer(0)).executes(c -> {
                        int id = IntegerArgumentType.getInteger(c, "id");
                        TickTaskExecutor.INSTANCE.submit(() -> {
                            boolean ok = LandmarkManager.loadById(id);
                            if (ok) {
                                int n = xaeroplus.feature.waypoint.LandmarkManager.getLastLoadCount();
                                c
                                    .getSource()
                                    .xaeroplus$sendSuccess(
                                        Component.literal(
                                            "Loaded " +
                                                n +
                                                " landmarks from landmarks" +
                                                id +
                                                ".json into set '" +
                                                xaeroplus.feature.waypoint.LandmarkManager.LANDMARKS_SET_ID +
                                                "' and switched to it."
                                        )
                                    );
                            } else {
                                c
                                    .getSource()
                                    .xaeroplus$sendFailure(
                                        Component.literal(
                                            "Failed to load landmarks" +
                                                id +
                                                ".json. Ensure it exists under config/xaeroplus-landmarks/ and is an array of objects with x,z,[name,icon]."
                                        )
                                    );
                            }
                        });
                        return 1;
                    })
                )
                .then(
                    literal("clear").executes(c -> {
                        TickTaskExecutor.INSTANCE.submit(() -> {
                            LandmarkManager.clear(Globals.getCurrentDimensionId());
                            c.getSource().xaeroplus$sendSuccess(Component.literal("Cleared landmarks."));
                        });
                        return 1;
                    })
                )
        );

        // Namespaced alias
        dispatcher.register(
            literal("xaeroplus:paths")
                .then(
                    argument("id", IntegerArgumentType.integer(0)).executes(c -> {
                        int id = IntegerArgumentType.getInteger(c, "id");
                        TickTaskExecutor.INSTANCE.submit(() -> {
                            var mod = ModuleManager.getModule(HardcodedPaths.class);
                            boolean ok = mod.loadPathById(id);
                            if (ok) {
                                c.getSource().xaeroplus$sendSuccess(Component.literal("Loaded path" + id + ".json and refreshed rendering."));
                            } else {
                                c
                                    .getSource()
                                    .xaeroplus$sendFailure(
                                        Component.literal(
                                            "Failed to load path" + id + ".json. Ensure it exists under config/xaeroplus-paths/ and format is valid."
                                        )
                                    );
                            }
                        });
                        return 1;
                    })
                )
                .then(
                    literal("clear").executes(c -> {
                        TickTaskExecutor.INSTANCE.submit(() -> {
                            var mod = ModuleManager.getModule(HardcodedPaths.class);
                            mod.clearPath();
                            c.getSource().xaeroplus$sendSuccess(Component.literal("Cleared current path and refreshed rendering."));
                        });
                        return 1;
                    })
                )
        );

        // Path tasks controls (modes + reset)
        dispatcher.register(
            literal("tbt_off").executes(c -> {
                TickTaskExecutor.INSTANCE.submit(() -> {
                    PathTasks.setMode(PathTasks.Mode.LF);
                    c.getSource().xaeroplus$sendSuccess(Component.literal("Path mode set to LF"));
                });
                return 1;
            })
        );
        dispatcher.register(
            literal("tbt_on").executes(c -> {
                TickTaskExecutor.INSTANCE.submit(() -> {
                    PathTasks.setMode(PathTasks.Mode.TBT);
                    c.getSource().xaeroplus$sendSuccess(Component.literal("Path mode set to TBT"));
                });
                return 1;
            })
        );
        dispatcher.register(
            literal("path_reset").executes(c -> {
                TickTaskExecutor.INSTANCE.submit(() -> {
                    PathTasks.reset();
                    c.getSource().xaeroplus$sendSuccess(Component.literal("Path triggers reset."));
                });
                return 1;
            })
        );
        // alias
        dispatcher.register(
            literal("reset").executes(c -> {
                TickTaskExecutor.INSTANCE.submit(() -> {
                    PathTasks.reset();
                    c.getSource().xaeroplus$sendSuccess(Component.literal("Path triggers reset."));
                });
                return 1;
            })
        );

        // Minimap visibility controls
        dispatcher.register(
            literal("minimap_disable").executes(c -> {
                TickTaskExecutor.INSTANCE.submit(() -> {
                    xaeroplus.Globals.minimapDisabled = true;
                    c.getSource().xaeroplus$sendSuccess(Component.literal("Xaero minimap disabled."));
                });
                return 1;
            })
        );
        dispatcher.register(
            literal("minimap_enable").executes(c -> {
                TickTaskExecutor.INSTANCE.submit(() -> {
                    xaeroplus.Globals.minimapDisabled = false;
                    c.getSource().xaeroplus$sendSuccess(Component.literal("Xaero minimap enabled."));
                });
                return 1;
            })
        );
        dispatcher.register(
            literal("minimap_toggle").executes(c -> {
                TickTaskExecutor.INSTANCE.submit(() -> {
                    xaeroplus.Globals.minimapDisabled = !xaeroplus.Globals.minimapDisabled;
                    c
                        .getSource()
                        .xaeroplus$sendSuccess(Component.literal("Xaero minimap " + (xaeroplus.Globals.minimapDisabled ? "disabled" : "enabled") + "."));
                });
                return 1;
            })
        );
    }
}
