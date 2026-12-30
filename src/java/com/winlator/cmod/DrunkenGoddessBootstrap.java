package com.winlator.cmod;

import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.PowerManager;
import android.os.StatFs;
import android.provider.Settings;
import android.widget.Toast;

import com.winlator.cmod.container.Container;
import com.winlator.cmod.container.ContainerManager;
import com.winlator.cmod.contents.AdrenotoolsManager;
import com.winlator.cmod.contents.ContentsManager;
import com.winlator.cmod.core.Callback;
import com.winlator.cmod.core.GPUInformation;
import com.winlator.cmod.xenvironment.ImageFs;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class DrunkenGoddessBootstrap {
    private static final String GAME_DIR = "/storage/emulated/0/Games/DrunkenGoddessReflux-RU";
    private static final String GAME_EXE = GAME_DIR
        + "/PUKEY_GODDESS_SHOT_TRICK/Binaries/Win64/PUKEY_GODDESS_SHOT_TRICK-Win64-Shipping.exe";
    private static final String GAME_PAK = GAME_DIR
        + "/PUKEY_GODDESS_SHOT_TRICK/Content/Paks/PUKEY_GODDESS_SHOT_TRICK-Windows.pak";
    private static final String GAME_UCAS = GAME_DIR
        + "/PUKEY_GODDESS_SHOT_TRICK/Content/Paks/PUKEY_GODDESS_SHOT_TRICK-Windows.ucas";
    private static final String GAME_UTOC = GAME_DIR
        + "/PUKEY_GODDESS_SHOT_TRICK/Content/Paks/PUKEY_GODDESS_SHOT_TRICK-Windows.utoc";
    private static final String GAME_DBGHELP = GAME_DIR + "/Engine/Binaries/ThirdParty/DbgHelp/dbghelp.dll";
    private static final String GAME_STEAM_API = GAME_DIR
        + "/Engine/Binaries/ThirdParty/Steamworks/Steamv164/Win64/steam_api64.dll";
    private static final String EXTRACT_SENTINEL = GAME_DIR + "/.extract_ok";
    private static final String GAME_ZIP_ASSET = "game_data.zip";
    private static final String WIN64 = "PUKEY_GODDESS_SHOT_TRICK/Binaries/Win64/";
    private static final String ADDON_INSTALLED = "dgr_fams_love_862f8499";
    private static final long BASE_EXTRACT_BYTES = 1128763295L;
    private static final long RESERVE_BYTES = 200000000L;

    private static final String OPT_ENV_VARS =
        "WRAPPER_MAX_IMAGE_COUNT=0 MESA_SHADER_CACHE_DISABLE=false MESA_SHADER_CACHE_MAX_SIZE=512MB "
        + "WINEESYNC=1 TU_DEBUG=noconform,nolrzfc DXVK_CONFIG=dxgi.maxDeviceMemory=1536;"
        + "dxgi.maxSharedMemory=1024;dxvk.enableMemoryDefrag=True VKD3D_SHADER_MODEL=6_6 "
        + "WINEDLLOVERRIDES=version=n,b;dwmapi=n,b;tabtip.exe=d";

    private static final String OPT_DRIVER_CONFIG =
        "vulkanVersion=1.3;version=turnip27.0.0;blacklistedExtensions=;maxDeviceMemory=1536;"
        + "presentMode=mailbox;syncFrame=0;disablePresentWait=0;resourceType=auto;bcnEmulation=auto;"
        + "bcnEmulationType=compute;bcnEmulationCache=0;gpuName=Device";

    private static final String CONTAINER_JSON =
        "{\"name\":\"Drunken Goddess Reflux RU\",\"screenSize\":\"1280x720\","
        + "\"wineVersion\":\"proton-11.0-7-arm64ec\","
        + "\"emulator\":\"FEXCore\",\"fexcoreVersion\":\"2611\",\"fexcorePreset\":\"INTERMEDIATE\","
        + "\"box64Version\":\"0.4.2\",\"box64Preset\":\"COMPATIBILITY\","
        + "\"envVars\":\"" + OPT_ENV_VARS + "\","
        + "\"graphicsDriver\":\"wrapper\","
        + "\"graphicsDriverConfig\":\"" + OPT_DRIVER_CONFIG + "\","
        + "\"rendererNative\":false,\"rendererPresentMode\":\"fifo\","
        + "\"dxwrapper\":\"dxvk+vkd3d\","
        + "\"dxwrapperConfig\":\"version=2.3.1,framerate=0,async=0,asyncCache=0,vkd3dVersion=None,"
        + "vkd3dLevel=12_1,ddrawrapper=none,csmt=3,gpuName=NVIDIA GeForce GTX 480,videoMemorySize=1536,"
        + "strict_shader_math=1,OffscreenRenderingMode=fbo,renderer=gl\","
        + "\"audioDriver\":\"alsa-oboe\","
        + "\"wincomponents\":\"direct3d=1,directsound=0,directmusic=0,directshow=0,directplay=0,xaudio=0,"
        + "vcrun2010=1\","
        + "\"drives\":\"F:\\/storage\\/emulated\\/0D:\\/storage\\/emulated\\/0\\/Download\","
        + "\"showFPS\":false,\"fullscreenStretched\":false,\"inputType\":4,\"startupSelection\":1,"
        + "\"desktopTheme\":\"DARK,IMAGE,#0277bd\"}";

    private static final String DESKTOP_ENTRY =
        "[Desktop Entry]\n"
        + "Name=Drunken Goddess Reflux RU\n"
        + "Exec=env WINEPREFIX=\"/home/xuser/.wine\" wine F:/Games/DrunkenGoddessReflux-RU/"
        + "PUKEY_GODDESS_SHOT_TRICK/Binaries/Win64/PUKEY_GODDESS_SHOT_TRICK-Win64-Shipping.exe\n"
        + "Type=Application\n"
        + "StartupNotify=true\n"
        + "Path=/home/xuser/.wine/dosdevices/f:/Games/DrunkenGoddessReflux-RU/PUKEY_GODDESS_SHOT_TRICK/"
        + "Binaries/Win64\n\n"
        + "[Extra Data]\n"
        + "execArgs=-dx11 -culture=ru\n"
        + "controlsProfile=579\n"
        + "simTouchScreen=0\n";

    private static final String ENGINE_INI_CONTENT =
        "[/Script/Engine.GarbageCollectionSettings]\r\n"
        + "gc.AllowParallelGC=False\r\n"
        + "gc.TimeBetweenPurgingPendingKillObjects=30\r\n";

    private static final String GAME_USER_SETTINGS_CONTENT =
        ";METADATA=(Diff=true, UseCommands=true)\r\n"
        + "[ScalabilityGroups]\r\n"
        + "sg.ResolutionQuality=66.6667023\r\n"
        + "sg.ViewDistanceQuality=0\r\n"
        + "sg.AntiAliasingQuality=0\r\n"
        + "sg.ShadowQuality=0\r\n"
        + "sg.GlobalIlluminationQuality=0\r\n"
        + "sg.ReflectionQuality=0\r\n"
        + "sg.PostProcessQuality=0\r\n"
        + "sg.TextureQuality=0\r\n"
        + "sg.EffectsQuality=3\r\n"
        + "sg.FoliageQuality=0\r\n"
        + "sg.ShadingQuality=0\r\n"
        + "sg.LandscapeQuality=0\r\n"
        + "\r\n"
        + "[/Script/Bacchus.BCS_GameUserSettings]\r\n"
        + "TextSpeedType=EBCS_TextSpeedType_Maximum\r\n"
        + "SoundVolumeMaster=100\r\n"
        + "SoundVolumeBGM=100\r\n"
        + "SoundVolumeSE=100\r\n"
        + "SoundVolumeVoice=100\r\n"
        + "LookSensitivityMouse=2\r\n"
        + "LookSensitivityGamepad=2\r\n"
        + "bInvertLookYMouse=False\r\n"
        + "bInvertLookYGamepad=False\r\n"
        + "MoveKeyPreset=WASD\r\n"
        + "BorderlessRenderResolution=(X=854,Y=480)\r\n"
        + "bBacchusDefaultsApplied=True\r\n"
        + "bMoveKeyPresetInitialized=True\r\n"
        + "bUseVSync=False\r\n"
        + "bUseDynamicResolution=False\r\n"
        + "ResolutionSizeX=1280\r\n"
        + "ResolutionSizeY=720\r\n"
        + "LastUserConfirmedResolutionSizeX=1280\r\n"
        + "LastUserConfirmedResolutionSizeY=720\r\n"
        + "FullscreenMode=1\r\n"
        + "LastConfirmedFullscreenMode=1\r\n"
        + "PreferredFullscreenMode=1\r\n"
        + "DisplayID=\r\n"
        + "DisplayIndex=-1\r\n"
        + "LastUserConfirmedDisplayID=\r\n"
        + "LastUserConfirmedDisplayIndex=-1\r\n"
        + "Version=5\r\n"
        + "AudioQualityLevel=0\r\n"
        + "LastConfirmedAudioQualityLevel=0\r\n"
        + "FrameRateLimit=30.000000\r\n"
        + "DynamicResolutionFrameTarget=0.000000\r\n"
        + "DesiredScreenWidth=1280\r\n"
        + "DesiredScreenHeight=720\r\n"
        + "LastUserConfirmedDesiredScreenWidth=1280\r\n"
        + "LastUserConfirmedDesiredScreenHeight=720\r\n"
        + "bUseHDRDisplayOutput=False\r\n"
        + "bUseHDRDisplayCalibration=False\r\n"
        + "\r\n"
        + "[/Script/Engine.GameUserSettings]\r\n"
        + "bUseDesiredScreenHeight=False\r\n";

    private static volatile boolean settingUp = false;
    private static volatile boolean storageDialogShowing = false;
    private static volatile boolean askedBatteryThisSession = false;
    private static final String LAST_LAUNCH = "dgr_last_guest_launch_ms";
    private static final String STAY_IN_WINLATOR = "dgr_stay_in_winlator";
    private static final long EARLY_RETURN_MS = 120000L;
    static int launchOwner;

    public static void ensureOnboardingFlag(MainActivity activity) {
        if (activity == null) {
            return;
        }
        Context ctx = activity.getApplicationContext();
        SharedPreferences prefs = ctx.getSharedPreferences(
            ctx.getPackageName() + "_preferences", Context.MODE_PRIVATE);
        if (!prefs.getBoolean("winz_onboarding_complete", false)) {
            prefs.edit()
                .putBoolean("winz_onboarding_complete", true)
                .putBoolean("touchscreen_toggle", false)
                .putBoolean("enable_wine_debug", false)
                .putBoolean("save_logs_to_file", false)
                .apply();
        }
    }

    public static void maybeAutoLaunch(MainActivity activity) {
        if (activity == null || activity.isFinishing()) {
            return;
        }
        Intent in = activity.getIntent();
        if (in != null && (in.getBooleanExtra("edit_input_controls", false)
                || in.getBooleanExtra("open_manager", false)
                || in.getIntExtra("selected_menu_item_id", 0) > 0)) {
            return;
        }
        ImageFs imageFs = ImageFs.find(activity.getApplicationContext());
        if (imageFs == null || !imageFs.isValid() || imageFs.getVersion() < 22) {
            return;
        }
        runSetupAndLaunch(activity);
    }

    public static void onRootFSReady(MainActivity activity) {
        if (activity == null) {
            return;
        }
        activity.runOnUiThread(new RootFSReadyTask(activity));
    }

    static boolean hasCoreGameFiles() {
        File exe = new File(GAME_EXE);
        File pak = new File(GAME_PAK);
        File ucas = new File(GAME_UCAS);
        File utoc = new File(GAME_UTOC);
        File dbghelp = new File(GAME_DBGHELP);
        File steamApi = new File(GAME_STEAM_API);
        return exe.exists() && exe.canRead() && exe.length() > 90000000L
            && pak.exists() && pak.length() > 500000000L
            && ucas.exists() && ucas.length() > 350000000L
            && utoc.exists() && utoc.length() > 100000L
            && dbghelp.exists() && dbghelp.length() > 1000000L
            && steamApi.exists() && steamApi.length() > 5000000L;
    }

    private static long gameSize(Context ctx) {
        // Сборщик сохраняет игровой ZIP без сжатия. Его размер учитывает все выбранные моды.
        try (AssetFileDescriptor archive = ctx.getAssets().openFd(GAME_ZIP_ASSET)) {
            long size = archive.getLength();
            if (size > 0) {
                return size;
            }
        } catch (java.io.IOException ignored) {
        }
        return BASE_EXTRACT_BYTES;
    }

    static boolean isGameDataPresent() {
        if (!hasCoreGameFiles()) {
            return false;
        }
        File sentinel = new File(EXTRACT_SENTINEL);
        if (sentinel.exists()) {
            return true;
        }
        try {
            writeText(sentinel, "ok\n");
        } catch (Throwable ignored) {
        }
        return true;
    }

    static boolean hasBundledGameZip(Context ctx) {
        try {
            InputStream in = ctx.getAssets().open(GAME_ZIP_ASSET);
            in.close();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    static void runSetupAndLaunch(MainActivity activity) {
        runSetupAndLaunch(activity, false);
    }

    static void runSetupAndLaunch(MainActivity activity, boolean retry) {
        Intent intent = activity.getIntent();
        if (intent != null && intent.getBooleanExtra(STAY_IN_WINLATOR, false)) {
            return;
        }
        int owner = System.identityHashCode(activity);
        if (settingUp || storageDialogShowing || activity.isFinishing()
                || ((android.app.Activity) activity).isDestroyed() || launchOwner == owner) {
            return;
        }

        if (Build.VERSION.SDK_INT >= 30) {
            if (!Environment.isExternalStorageManager()) {
                storageDialogShowing = true;
                new AlertDialog.Builder(activity)
                    .setTitle("Доступ к файлам")
                    .setMessage("Для распаковки игры в папку " + GAME_DIR + " нужен доступ ко всем файлам.\n\n"
                        + "Откройте настройки. Разрешите доступ и вернитесь в приложение.")
                    .setCancelable(false)
                    .setPositiveButton("Открыть настройки", new StoragePermClick(activity))
                    .setNegativeButton("Позже", new StoragePermCancel())
                    .show();
                return;
            }
        } else if (Build.VERSION.SDK_INT >= 23
                && activity.checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE")
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        Context ctx = activity.getApplicationContext();
        SharedPreferences prefs = ctx.getSharedPreferences(
            ctx.getPackageName() + "_preferences", Context.MODE_PRIVATE);
        if (Build.VERSION.SDK_INT >= 23 && !askedBatteryThisSession && !prefs.getBoolean("dgr_asked_battery", false)) {
            askedBatteryThisSession = true;
            try {
                PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
                if (pm != null && !pm.isIgnoringBatteryOptimizations(ctx.getPackageName())) {
                    prefs.edit().putBoolean("dgr_asked_battery", true).apply();
                    Intent bat = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    bat.setData(Uri.parse("package:" + ctx.getPackageName()));
                    activity.startActivity(bat);
                    return;
                } else {
                    prefs.edit().putBoolean("dgr_asked_battery", true).apply();
                }
            } catch (Throwable ignored) {
                prefs.edit().putBoolean("dgr_asked_battery", true).apply();
            }
        }

        // Winlator возвращается в MainActivity в новом процессе после выхода из Wine.
        boolean restarted = intent != null && (intent.getFlags() & Intent.FLAG_ACTIVITY_CLEAR_TASK) != 0;
        long lastLaunch = prefs.getLong(LAST_LAUNCH, 0L);
        long elapsed = System.currentTimeMillis() - lastLaunch;
        boolean rapidReturn = lastLaunch > 0L && elapsed >= 0L && elapsed < EARLY_RETURN_MS;
        if (!retry && (restarted || rapidReturn)) {
            launchOwner = owner;
            RootFSReadyTask buttons = new RootFSReadyTask(activity);
            new AlertDialog.Builder(activity)
                .setTitle("Игра завершилась")
                .setMessage("Чтобы изменить настройки Winlator, нажмите «Остаться».")
                .setCancelable(false)
                .setPositiveButton("Повторить", buttons)
                .setNegativeButton("Выйти", buttons)
                .setNeutralButton("Остаться", buttons)
                .show();
            return;
        }

        boolean needExtract = !isGameDataPresent();
        if (needExtract && !hasBundledGameZip(ctx)) {
            new AlertDialog.Builder(activity)
                .setTitle("Нет файлов игры")
                .setMessage("Не удалось найти файл\n" + GAME_EXE
                    + "\n\nСкопируйте игру в папку " + GAME_DIR + ". Перезапустите приложение.")
                .setPositiveButton("OK", null)
                .show();
            return;
        }

        if (needExtract) {
            try {
                StatFs sf = new StatFs(Environment.getExternalStorageDirectory().getPath());
                long avail = sf.getAvailableBytes();
                long needed = gameSize(ctx) + RESERVE_BYTES;
                if (avail < needed) {
                    long availMb = avail / (1024L * 1024L);
                    long neededMb = (needed + 1048575L) / 1048576L;
                    new AlertDialog.Builder(activity)
                        .setTitle("Мало места")
                        .setMessage("Для распаковки нужно " + neededMb + " МиБ.\nСвободно " + availMb + " МиБ.")
                        .setPositiveButton("OK", null)
                        .show();
                    return;
                }
            } catch (Throwable ignored) {
            }
        }

        // Не допускаем второй запуск из onResume или обработчика готовности файловой системы.
        launchOwner = owner;
        settingUp = true;
        new Thread(new SetupWorker(activity, needExtract)).start();
    }

    static void extractBundledGame(MainActivity activity) throws Exception {
        boolean addonOnly = hasCoreGameFiles();
        long expectedBytes = addonOnly ? PakMigration.addonSize(activity) : gameSize(activity);
        final ProgressDialog[] dialogHolder = new ProgressDialog[1];
        final CountDownLatch uiLatch = new CountDownLatch(1);
        activity.runOnUiThread(new ShowProgressTask(activity, dialogHolder, uiLatch));
        uiLatch.await(10, TimeUnit.SECONDS);

        File destRoot = new File(GAME_DIR);
        destRoot.mkdirs();
        try {
            new File(EXTRACT_SENTINEL).delete();
        } catch (Throwable ignored) {
        }
        String destCanonical = destRoot.getCanonicalPath();
        long totalWritten = 0L;
        long lastUiBytes = 0L;
        byte[] buf = new byte[262144];

        try {
            InputStream raw = activity.getApplicationContext().getAssets().open(GAME_ZIP_ASSET);
            ZipInputStream zis = new ZipInputStream(new BufferedInputStream(raw, 262144));
            try {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    String name = entry.getName();
                    if (name == null || name.length() == 0) {
                        zis.closeEntry();
                        continue;
                    }
                    // При обновлении читаем только мод в начале архива. Игру и другие моды не заменяем.
                    if (addonOnly && !name.startsWith(WIN64 + "ue4ss/") && !name.equals(WIN64 + "dwmapi.dll")) {
                        break;
                    }
                    File outFile = new File(destRoot, name);
                    String outCanonical = outFile.getCanonicalPath();
                    if (!outCanonical.startsWith(destCanonical + File.separator)
                            && !outCanonical.equals(destCanonical)) {
                        throw new SecurityException("Недопустимый путь в архиве. " + name);
                    }
                    if (entry.isDirectory()) {
                        outFile.mkdirs();
                    } else {
                        File parent = outFile.getParentFile();
                        if (parent != null) {
                            parent.mkdirs();
                        }
                        FileOutputStream fos = new FileOutputStream(outFile);
                        try {
                            int n;
                            while ((n = zis.read(buf)) > 0) {
                                fos.write(buf, 0, n);
                                totalWritten += n;
                                if (totalWritten - lastUiBytes >= 4194304L) {
                                    lastUiBytes = totalWritten;
                                    int pct = (int) Math.min(99L, (totalWritten * 100L) / expectedBytes);
                                    int mb = (int) (totalWritten / (1024L * 1024L));
                                    activity.runOnUiThread(new UpdateProgressTask(dialogHolder, pct, mb));
                                }
                            }
                        } finally {
                            fos.close();
                        }
                    }
                    zis.closeEntry();
                }
            } finally {
                zis.close();
            }
            activity.runOnUiThread(new UpdateProgressTask(dialogHolder, 100, (int) (totalWritten / (1024L * 1024L))));
        } finally {
            activity.runOnUiThread(new DismissProgressTask(dialogHolder));
        }

        if (!hasCoreGameFiles() || (addonOnly && totalWritten != expectedBytes)) {
            throw new RuntimeException("Распаковка прервалась. Перезапустите приложение.");
        }
        try {
            writeText(new File(EXTRACT_SENTINEL), "ok\n");
        } catch (Throwable ignored) {
        }
        if (!isGameDataPresent()) {
            throw new RuntimeException("Распаковка прервалась. Перезапустите приложение.");
        }
    }

    static void prepareEnvironment(MainActivity activity, boolean needExtract) throws Exception {
        if (!needExtract) {
            PakMigration.restore(activity, new File(GAME_PAK));
        }
        Context ctx = activity.getApplicationContext();
        SharedPreferences prefs = ctx.getSharedPreferences(
            ctx.getPackageName() + "_preferences", Context.MODE_PRIVATE);
        File win64 = new File(GAME_DIR, WIN64);
        if (needExtract || !prefs.getBoolean(ADDON_INSTALLED, false)) {
            if (needExtract || (!new File(win64, "dwmapi.dll").exists() && !new File(win64, "ue4ss").exists())) {
                extractBundledGame(activity);
            }
            prefs.edit().putBoolean(ADDON_INSTALLED, true).apply();
        }
        PakMigration.localize(ctx, win64);
        if (!prefs.getBoolean("dgr_ludashi_v1_configured", false)) {
            prefs.edit()
                .putBoolean("winz_onboarding_complete", true)
                .putBoolean("touchscreen_toggle", false)
                .putBoolean("enable_wine_debug", false)
                .putBoolean("save_logs_to_file", false)
                .putBoolean("dgr_ludashi_v1_configured", true)
                .apply();
        }

        File profile = new File(ctx.getFilesDir(), "profiles/controls-579.icp");
        if (!profile.exists()) {
            copyAsset(ctx, "dgr-controls-579.icp", profile);
        }

        File versionDll = new File(GAME_DIR + "/PUKEY_GODDESS_SHOT_TRICK/Binaries/Win64/version.dll");
        if (!versionDll.exists() || prefs.getInt("dgr_ru_dll_ver", 0) < 3) {
            try {
                copyAsset(ctx, "dgr_version_vi2.dll", versionDll);
                prefs.edit().putInt("dgr_ru_dll_ver", 3).apply();
            } catch (Throwable ignored) {
            }
        }

        patchExeVideoDecoder(new File(GAME_EXE));

        File rootDir = new File(ctx.getFilesDir(), "imagefs");
        File containerDir = new File(rootDir, "home/xuser-1");
        File containerJson = new File(containerDir, ".container");

        if (!containerJson.exists()) {
            ContainerManager cm = new ContainerManager(ctx);
            ContentsManager contents = new ContentsManager(ctx);
            contents.syncContents();
            final CountDownLatch latch = new CountDownLatch(1);
            final Container[] created = new Container[1];
            JSONObject data = new JSONObject(CONTAINER_JSON);
            data.put("graphicsDriverConfig", resolveDriverConfig(ctx));
            activity.runOnUiThread(new CreateContainerTask(cm, contents, data, created, latch));
            latch.await(180, TimeUnit.SECONDS);
            if (created[0] == null && !containerJson.exists()) {
                throw new RuntimeException("Не удалось создать контейнер.");
            }
            prefs.edit().putInt("dgr_ludashi_mem_opt_ver", 3).apply();
        } else if (prefs.getInt("dgr_ludashi_mem_opt_ver", 0) < 3) {
            try {
                JSONObject existing = new JSONObject(readText(containerJson));
                existing.put("envVars", OPT_ENV_VARS);
                existing.put("graphicsDriverConfig", resolveDriverConfig(ctx));
                existing.put("startupSelection", 1);
                JSONObject extra = existing.optJSONObject("extraData");
                if (extra != null) {
                    extra.remove("dxwrapper");
                    extra.remove("startupSelection");
                }
                writeText(containerJson, existing.toString());
                prefs.edit().putInt("dgr_ludashi_mem_opt_ver", 3).apply();
            } catch (Throwable ignored) {
            }
        }

        if (containerJson.exists() && !prefs.getBoolean("dgr_ue4ss_wine_v1", false)) {
            JSONObject existing = new JSONObject(readText(containerJson));
            String env = existing.optString("envVars", OPT_ENV_VARS);
            String updated = env.replace("version=n,b;tabtip.exe=d", "version=n,b;dwmapi=n,b;tabtip.exe=d");
            if (!env.equals(updated)) {
                existing.put("envVars", updated);
                writeText(containerJson, existing.toString());
            }
            prefs.edit().putBoolean("dgr_ue4ss_wine_v1", true).apply();
        }

        File desktopDir = new File(containerDir, ".wine/drive_c/users/xuser/Desktop");
        desktopDir.mkdirs();
        File desktopFile = new File(desktopDir, "DrunkenGoddessRefluxUE4SS.desktop");
        if (!desktopFile.exists()) {
            writeText(desktopFile, DESKTOP_ENTRY);
        }

        File ueCfgDir = new File(containerDir,
            ".wine/drive_c/users/xuser/AppData/Local/PUKEY_GODDESS_SHOT_TRICK/Saved/Config/Windows");
        ueCfgDir.mkdirs();
        File engineIni = new File(ueCfgDir, "Engine.ini");
        if (!engineIni.exists() || prefs.getInt("dgr_ludashi_ini_ver", 0) < 2) {
            if (engineIni.exists()) {
                engineIni.setWritable(true);
            }
            writeText(engineIni, ENGINE_INI_CONTENT);
            engineIni.setReadOnly();
            prefs.edit().putInt("dgr_ludashi_ini_ver", 2).apply();
        }

        File gameUserSettings = new File(ueCfgDir, "GameUserSettings.ini");
        if (!gameUserSettings.exists()) {
            writeText(gameUserSettings, GAME_USER_SETTINGS_CONTENT);
        }
    }

    private static String resolveDriverConfig(Context ctx) {
        String driver = "turnip27.0.0";
        try {
            new AdrenotoolsManager(ctx).extractDriverFromResources("turnip27.0.0");
            if (!GPUInformation.isDriverSupported("turnip27.0.0", ctx)) {
                driver = "System";
            }
        } catch (Throwable ignored) {
        }
        return OPT_DRIVER_CONFIG.replace(";version=turnip27.0.0;", ";version=" + driver + ";");
    }

    private static void patchExeVideoDecoder(File exe) {
        if (exe == null || !exe.exists() || !exe.canWrite() || exe.length() < 90000000L) {
            return;
        }
        long[] offsets = new long[] { 0x546560eL, 0x546616eL };
        byte[] orig = new byte[] { 0x0f, (byte) 0x84, (byte) 0x9e, 0x06, 0x00, 0x00 };
        byte[] repl = new byte[] { (byte) 0xe9, (byte) 0x9f, 0x06, 0x00, 0x00, (byte) 0x90 };
        try {
            RandomAccessFile raf = new RandomAccessFile(exe, "rw");
            try {
                byte[] buf = new byte[6];
                for (int i = 0; i < offsets.length; i++) {
                    raf.seek(offsets[i]);
                    if (raf.read(buf) == 6
                            && buf[0] == orig[0] && buf[1] == orig[1] && buf[2] == orig[2]
                            && buf[3] == orig[3] && buf[4] == orig[4] && buf[5] == orig[5]) {
                        raf.seek(offsets[i]);
                        raf.write(repl);
                    }
                }
            } finally {
                raf.close();
            }
        } catch (Throwable ignored) {
        }
    }

    private static String readText(File src) throws Exception {
        FileInputStream in = new FileInputStream(src);
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                baos.write(buf, 0, n);
            }
            return new String(baos.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }

    private static void copyAsset(Context ctx, String assetName, File dst) throws Exception {
        if (dst.getParentFile() != null) {
            dst.getParentFile().mkdirs();
        }
        InputStream in = ctx.getAssets().open(assetName);
        try {
            OutputStream out = new FileOutputStream(dst);
            try {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                }
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
        dst.setReadable(true, false);
    }

    private static void writeText(File dst, String content) throws Exception {
        if (dst.getParentFile() != null) {
            dst.getParentFile().mkdirs();
        }
        FileOutputStream out = new FileOutputStream(dst);
        try {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        } finally {
            out.close();
        }
    }

    static final class StoragePermClick implements DialogInterface.OnClickListener {
        private final MainActivity activity;
        StoragePermClick(MainActivity a) { this.activity = a; }
        @Override public void onClick(DialogInterface d, int which) {
            storageDialogShowing = false;
            try {
                Intent perm = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                perm.setData(Uri.parse("package:" + activity.getPackageName()));
                activity.startActivity(perm);
            } catch (Throwable t) {
                try {
                    activity.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                } catch (Throwable ignored) {
                }
            }
        }
    }

    static final class StoragePermCancel implements DialogInterface.OnClickListener {
        @Override public void onClick(DialogInterface d, int which) {
            storageDialogShowing = false;
        }
    }

    static final class ShowProgressTask implements Runnable {
        private final MainActivity activity;
        private final ProgressDialog[] holder;
        private final CountDownLatch latch;
        ShowProgressTask(MainActivity a, ProgressDialog[] h, CountDownLatch l) {
            this.activity = a; this.holder = h; this.latch = l;
        }
        @Override public void run() {
            try {
                if (!activity.isFinishing()) {
                    ProgressDialog pd = new ProgressDialog(activity);
                    pd.setTitle("Drunken Goddess Reflux RU");
                    pd.setMessage("Распаковка игры…");
                    pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
                    pd.setMax(100);
                    pd.setProgress(0);
                    pd.setCancelable(false);
                    pd.show();
                    holder[0] = pd;
                }
            } finally {
                latch.countDown();
            }
        }
    }

    static final class UpdateProgressTask implements Runnable {
        private final ProgressDialog[] holder;
        private final int pct;
        private final int mb;
        UpdateProgressTask(ProgressDialog[] h, int p, int m) {
            this.holder = h; this.pct = p; this.mb = m;
        }
        @Override public void run() {
            ProgressDialog pd = holder[0];
            if (pd != null && pd.isShowing()) {
                pd.setProgress(pct);
                pd.setMessage("Распаковка игры…\n" + mb + " МиБ (" + pct + "%)");
            }
        }
    }

    static final class DismissProgressTask implements Runnable {
        private final ProgressDialog[] holder;
        DismissProgressTask(ProgressDialog[] h) { this.holder = h; }
        @Override public void run() {
            ProgressDialog pd = holder[0];
            if (pd != null) {
                try {
                    pd.dismiss();
                } catch (Throwable ignored) {
                }
                holder[0] = null;
            }
        }
    }

    static final class ContainerCreatedCallback implements Callback {
        private final Container[] holder;
        private final CountDownLatch latch;
        ContainerCreatedCallback(Container[] h, CountDownLatch l) { this.holder = h; this.latch = l; }
        @Override public void call(Object c) {
            if (c instanceof Container) {
                holder[0] = (Container) c;
            }
            latch.countDown();
        }
    }

    static final class CreateContainerTask implements Runnable {
        private final ContainerManager cm;
        private final ContentsManager contents;
        private final JSONObject data;
        private final Container[] holder;
        private final CountDownLatch latch;
        CreateContainerTask(ContainerManager cm, ContentsManager contents, JSONObject d,
                            Container[] h, CountDownLatch l) {
            this.cm = cm; this.contents = contents; this.data = d; this.holder = h; this.latch = l;
        }
        @Override public void run() {
            cm.createContainerAsync(data, contents, new ContainerCreatedCallback(holder, latch));
        }
    }

    static final class RootFSReadyTask implements Runnable, DialogInterface.OnClickListener {
        private final MainActivity activity;
        RootFSReadyTask(MainActivity a) {
            this.activity = a;
        }

        @Override public void run() {
            runSetupAndLaunch(activity);
        }

        @Override public void onClick(DialogInterface dialog, int which) {
            if (launchOwner != System.identityHashCode(activity)) {
                return;
            }
            if (which == DialogInterface.BUTTON_POSITIVE) {
                launchOwner = 0;
                runSetupAndLaunch(activity, true);
                return;
            }
            Context ctx = activity.getApplicationContext();
            ctx.getSharedPreferences(ctx.getPackageName() + "_preferences", Context.MODE_PRIVATE)
                .edit().putLong(LAST_LAUNCH, 0L).commit();
            if (which == DialogInterface.BUTTON_NEUTRAL) {
                // Сохраняем выбор в текущем окне, в том числе при его пересоздании.
                Intent intent = activity.getIntent();
                if (intent != null) {
                    intent.putExtra(STAY_IN_WINLATOR, true);
                }
                return;
            }
            activity.finish();
        }
    }

    static final class LaunchTask implements Runnable {
        private final MainActivity activity;
        private final String shortcutPath;
        LaunchTask(MainActivity a, String p) { this.activity = a; this.shortcutPath = p; }
        @Override public void run() {
            if (activity.isFinishing() || ((android.app.Activity) activity).isDestroyed()) {
                return;
            }
            Intent launch = new Intent(activity, XServerDisplayActivity.class);
            launch.putExtra("container_id", 1);
            launch.putExtra("shortcut_path", shortcutPath);
            // Сохраняем отметку синхронно. При сбое Winlator завершает процесс Android.
            Context ctx = activity.getApplicationContext();
            ctx.getSharedPreferences(ctx.getPackageName() + "_preferences", Context.MODE_PRIVATE)
                .edit().putLong(LAST_LAUNCH, System.currentTimeMillis()).commit();
            activity.startActivity(launch);
            activity.finish();
        }
    }

    static final class ErrorTask implements Runnable {
        private final MainActivity activity;
        private final String msg;
        ErrorTask(MainActivity a, String m) { this.activity = a; this.msg = m; }
        @Override public void run() {
            if (launchOwner == System.identityHashCode(activity)) {
                launchOwner = 0;
            }
            Toast.makeText(activity, "Ошибка запуска. " + msg, Toast.LENGTH_LONG).show();
        }
    }

    static final class SetupWorker implements Runnable {
        private final MainActivity activity;
        private final boolean needExtract;
        SetupWorker(MainActivity a, boolean extract) { this.activity = a; this.needExtract = extract; }
        @Override public void run() {
            try {
                prepareEnvironment(activity, needExtract);
                String shortcutPath = new File(activity.getFilesDir(),
                    "imagefs/home/xuser-1/.wine/drive_c/users/xuser/Desktop/DrunkenGoddessRefluxUE4SS.desktop")
                    .getAbsolutePath();
                activity.runOnUiThread(new LaunchTask(activity, shortcutPath));
            } catch (Throwable t) {
                activity.runOnUiThread(new ErrorTask(activity, String.valueOf(t.getMessage())));
            } finally {
                settingUp = false;
            }
        }
    }
}
