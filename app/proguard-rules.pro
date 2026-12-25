# UltimateWallpapers ProGuard / R8 rules (GPLv3)

# Keep Kotlinx Serialization models & enum names intact for Room JSON / DataStore persistence
-keepattributes *Annotation*, InnerClasses
-keep class io.github.ultimatewallpapers.data.model.** { *; }
-keepclassmembers enum io.github.ultimatewallpapers.data.model.** { *; }

# Keep Room database & entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep class io.github.ultimatewallpapers.data.db.AlbumSummary { *; }

# Keep service, tile, and widget entry points
-keep class io.github.ultimatewallpapers.wallpaper.UltimateWallpaperService { *; }
-keep class io.github.ultimatewallpapers.tiles.** { *; }
-keep class io.github.ultimatewallpapers.widget.** { *; }
