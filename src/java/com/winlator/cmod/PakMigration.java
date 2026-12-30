package com.winlator.cmod;

import android.content.Context;
import android.content.SharedPreferences;
import android.system.Os;
import android.util.Log;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class PakMigration {
    private static final String PAKS = "PUKEY_GODDESS_SHOT_TRICK/Content/Paks/";
    private static final String NAME = "PUKEY_GODDESS_SHOT_TRICK-Windows.";
    private static final String[] EXT = {"ucas", "utoc", "pak"};
    private static final long[] OLD_SIZE = {390222896L, 849025L, 566502631L};
    private static final long[] NEW_SIZE = {390353968L, 849253L, 592616620L};
    private static final String[] OLD_HASH = {
        "f8a3f3be3a1f9ea80dda36cb6fe09f96c18211a974d036111f4c97454dd7a73a",
        "e6869a9cfdb0c2e4deaaa85e697ff026c02623038664423a3719d443049a7611",
        "ddbbf5e79f19b4ed1d806850c7948c090e9ea2aaa8d6abd8c74f8aba1b9722a6"
    };
    private static final String[] NEW_HASH = {
        "e087e24acbb4ce5fde85f1d8c914895fd8488d15ddbeed9d25e7663fb4c18cbd",
        "ecc47f9fe5d81e2d5b95e552f92fb07d4d1ca243726c0d4091ec2b641f91cb25",
        "fc7c568a24015da70d7143b229369b9e9d37cb0b2f45713370437c48d88bc944"
    };

    private static final String ASSETS = "fams-ru/";
    private static final String VOICES = "ue4ss/Mods/PukeyStoryPatch/voices_ru";
    private static final String STORY_RU =
        "a77eea2528c4bc24f983dcd0c22e598c012b3184a839e935873e896ed64aa045";
    private static final String[] UI_PATHS = {
        "ue4ss/Mods/PukeyCheatMenu/Scripts/main.lua",
        "ue4ss/Mods/PukeyStoryPatch/Scripts/main.lua",
        "ue4ss/Mods/PukeyStoryPatch/notice.txt"
    };
    private static final String[] UI_ORIGINAL = {
        "83f88d1f05fcacb62d06d8678c98a2e4d1217a49f7ec93cdbd6353a3b41b5492",
        "e9ebc7029e6eb9bed8534c076a33be03061918b486779fb2a8dce8dd7fa44160",
        "5fe94b341102d1a4aa35a06e3014282e7596b0b798c19db7bc50741ec31db6c3"
    };
    private static final String[] UI_FIRST_RU = {
        "94a44f2bd4264acb64779bd79289f22d0347ea9820ddd730c49dac4e35b58f50",
        "8162437e3ba3f7f299845905af40ebe35e67e70e9348c4a3317a8bc0b84cb438",
        "f9d3083a22e7a658e79ea44ca1ba62b089c887bb168d4668757c3bcae25bd056"
    };

    private static boolean matches(File file, long length, String expected, byte[] buffer) throws Exception {
        if (file.length() != length || !file.isFile() || Files.isSymbolicLink(file.toPath())) {
            return false;
        }
        try (FileInputStream in = new FileInputStream(file)) {
            return expected.equals(digest(in, buffer));
        }
    }

    private static String digest(InputStream in, byte[] buffer) throws Exception {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        int n;
        while ((n = in.read(buffer)) != -1) {
            sha.update(buffer, 0, n);
        }
        StringBuilder text = new StringBuilder(64);
        for (byte b : sha.digest()) {
            text.append(Character.forDigit((b & 255) >>> 4, 16));
            text.append(Character.forDigit(b & 15, 16));
        }
        return text.toString();
    }

    public static long addonSize(Context ctx) throws IOException {
        long size = 0;
        try (InputStream in = ctx.getAssets().open(ASSETS + "size.txt")) {
            int digit;
            while ((digit = in.read()) != -1) {
                if (digit < '0' || digit > '9' || size > (Long.MAX_VALUE - (digit - '0')) / 10) {
                    throw new IOException("Некорректный размер дополнения Fam’s Love.");
                }
                size = size * 10 + (digit - '0');
            }
        }
        if (size == 0) {
            throw new IOException("Не задан размер дополнения Fam’s Love.");
        }
        return size;
    }

    public static void localize(Context ctx, File win64) {
        updateControls(ctx, 579, "dgr-controls-579.icp", 1303L,
            "5a9ed0fd5d58104f75544e3ef2c0b8a5d53f912e19646a0551e3d908e281bf52");
        updateControls(ctx, 579, "dgr-controls-579.icp", 1303L,
            "3fde40713c1b1d631af8eecd2a610ed69f335ad0b14342869aebc64f4237c805");
        SharedPreferences prefs = ctx.getSharedPreferences("dgr_fams_ui", Context.MODE_PRIVATE);
        byte[] buffer = new byte[16384];
        try {
            updateVoices(ctx, win64, prefs, buffer);
        } catch (Exception e) {
            Log.w("DgrFams", "Не удалось прочитать список озвучки Fam’s Love.", e);
        }
        for (int i = 0; i < UI_PATHS.length; i++) {
            try {
                updateAsset(ctx, win64, prefs, UI_PATHS[i], i, buffer);
            } catch (Exception e) {
                Log.w("DgrFams", "Не удалось обновить перевод " + UI_PATHS[i], e);
            }
        }
    }

    private static void updateVoices(Context ctx, File win64, SharedPreferences prefs, byte[] buffer)
            throws IOException {
        String[] clips = ctx.getAssets().list(ASSETS + VOICES);
        if (clips == null || clips.length == 0) {
            return;
        }
        File main = new File(win64, UI_PATHS[1]);
        if (!main.isFile() || !main.getCanonicalFile().equals(new File(win64.getCanonicalFile(), UI_PATHS[1]))) {
            return;
        }
        File folder = new File(win64, VOICES);
        if (Files.isSymbolicLink(folder.toPath())
                || !folder.getCanonicalFile().equals(new File(win64.getCanonicalFile(), VOICES))) {
            return;
        }
        if (!folder.isDirectory() && !folder.mkdir()) {
            throw new IOException("Не удалось создать папку озвучки Fam’s Love.");
        }
        for (String name : clips) {
            if (!name.matches("[A-Za-z0-9_-]+\\.wav")) {
                continue;
            }
            try {
                updateAsset(ctx, win64, prefs, VOICES + "/" + name, -1, buffer);
            } catch (Exception e) {
                Log.w("DgrFams", "Не удалось обновить запись " + name, e);
            }
        }
    }

    private static void updateControls(Context ctx, int id, String asset, long size, String oldHash) {
        File profile = new File(ctx.getFilesDir(), "profiles/controls-" + id + ".icp");
        try {
            // Обновляем только штатную раскладку. Сохраняем ручные правки пользователя.
            byte[] buffer = new byte[4096];
            if (!matches(profile, size, oldHash, buffer)) {
                return;
            }
            File temp = File.createTempFile(".dgr-profile-", ".tmp", profile.getParentFile());
            try {
                try (InputStream source = ctx.getAssets().open(asset)) {
                    copy(source, temp, buffer, 65536L);
                }
                if (temp.length() > 0 && matches(profile, size, oldHash, buffer)) {
                    Os.rename(temp.getAbsolutePath(), profile.getAbsolutePath());
                    Log.i("DgrControls", "Обновлена раскладка профиля " + id);
                }
            } finally {
                temp.delete();
            }
        } catch (Exception e) {
            Log.w("DgrControls", "Не удалось обновить профиль " + id, e);
        }
    }

    private static void updateAsset(Context ctx, File win64, SharedPreferences prefs, String path, int uiIndex,
            byte[] buffer) throws Exception {
        File target = new File(win64, path);
        if (Files.isSymbolicLink(target.toPath())
                || !target.getCanonicalFile().equals(new File(win64.getCanonicalFile(), path))) {
            return;
        }
        // Недостающую запись можно добавить. Удалённый сценарий не восстанавливаем.
        boolean absent = !target.exists();
        if (absent ? uiIndex >= 0 : !target.isFile()) {
            return;
        }
        String current = null;
        long length = target.length();
        if (!absent) {
            try (InputStream in = new FileInputStream(target)) {
                current = digest(in, buffer);
            }
        }
        String packaged;
        try (InputStream in = ctx.getAssets().open(ASSETS + path)) {
            packaged = digest(in, buffer);
        }
        String installed = prefs.getString(path, "");
        if (!packaged.equals(current)) {
            boolean knownText = uiIndex >= 0 && (UI_ORIGINAL[uiIndex].equals(current)
                || UI_FIRST_RU[uiIndex].equals(current) || (uiIndex == 1 && STORY_RU.equals(current)));
            if (!absent && !knownText && !installed.equals(current)) {
                return;
            }
            File temp = File.createTempFile(".dgr-ru-", ".tmp", target.getParentFile());
            try {
                try (InputStream in = ctx.getAssets().open(ASSETS + path)) {
                    copy(in, temp, buffer, Long.MAX_VALUE);
                }
                if (temp.length() == 0 || !matches(temp, temp.length(), packaged, buffer)) {
                    throw new IOException("Не удалось проверить перевод " + path);
                }
                if (absent) {
                    // При создании не затираем файл, который появился во время копирования.
                    Files.move(temp.toPath(), target.toPath());
                } else {
                    // Пользователь мог отредактировать файл во время подготовки обновления.
                    if (!matches(target, length, current, buffer)) {
                        return;
                    }
                    Os.rename(temp.getAbsolutePath(), target.getAbsolutePath());
                }
            } finally {
                temp.delete();
            }
        }
        // Сохраняем хеш только после успешной установки или при первом запуске готового перевода.
        if (!packaged.equals(installed)) {
            prefs.edit().putString(path, packaged).commit();
        }
    }

    private static void copy(InputStream in, File target, byte[] buffer, long limit) throws IOException {
        try (FileOutputStream out = new FileOutputStream(target)) {
            long size = 0;
            int n;
            while ((n = in.read(buffer)) != -1) {
                size += n;
                if (size > limit) {
                    throw new IOException("Размер файла обновления превышает допустимый.");
                }
                out.write(buffer, 0, n);
            }
            out.getFD().sync();
        }
    }

    public static void restore(Context ctx, File pak) throws Exception {
        updateControls(ctx, 5, "inputcontrols/profiles/controls-5.icp", 982L,
            "c584ab462d8a0dbb0ac43e7258adfa84346f9c78d48d5bfd65c25919df7718fd");
        updateControls(ctx, 5, "inputcontrols/profiles/controls-5.icp", 981L,
            "589c1913ee79525e9a5f3e82067ed206a388aaac66b21ac1980e0a16dadc42e6");
        File parent = pak.getParentFile();
        File[] files = new File[EXT.length];
        File[] temp = new File[EXT.length];
        boolean[] replace = new boolean[EXT.length];
        byte[] buffer = new byte[262144];
        for (int i = 0; i < EXT.length; i++) {
            files[i] = new File(parent, NAME + EXT[i]);
            replace[i] = matches(files[i], OLD_SIZE[i], OLD_HASH[i], buffer);
        }
        // Не смешиваем пользовательский контейнер с другим индексом.
        if (replace[0] != replace[1]) {
            int unchanged = replace[0] ? 1 : 0;
            if (!matches(files[unchanged], NEW_SIZE[unchanged], NEW_HASH[unchanged], buffer)) {
                replace[0] = false;
                replace[1] = false;
            }
        }
        long required = 0;
        int remaining = 0;
        for (int i = 0; i < EXT.length; i++) {
            if (replace[i]) {
                required += NEW_SIZE[i];
                remaining++;
            }
        }
        if (remaining == 0) {
            return;
        }
        long free = parent.getUsableSpace();
        if (free > 0 && free < required) {
            throw new IOException("Для обновления файлов игры нужно " + ((required + 1048575L) / 1048576L) + " МиБ.");
        }
        try {
            // До замены проверяем все подготовленные файлы. Другие записи архива пропускаем.
            try (InputStream source = ctx.getAssets().open("game_data.zip");
                    ZipInputStream zip = new ZipInputStream(new BufferedInputStream(source, buffer.length))) {
                ZipEntry entry;
                while (remaining > 0 && (entry = zip.getNextEntry()) != null) {
                    for (int i = 0; i < EXT.length; i++) {
                        if (replace[i] && temp[i] == null && (PAKS + NAME + EXT[i]).equals(entry.getName())) {
                            temp[i] = File.createTempFile(".dgr-update-", ".tmp", parent);
                            copy(zip, temp[i], buffer, NEW_SIZE[i]);
                            if (!matches(temp[i], NEW_SIZE[i], NEW_HASH[i], buffer)) {
                                throw new IOException("Нарушена целостность " + files[i].getName());
                            }
                            remaining--;
                            break;
                        }
                    }
                    while (zip.read(buffer) != -1) {
                        // Читаем крупные пропускаемые записи блоками по 256 КиБ.
                    }
                    zip.closeEntry();
                }
            }
            if (remaining != 0) {
                throw new IOException("В архиве отсутствуют файлы обновления игры.");
            }
            for (int i = 0; i < EXT.length; i++) {
                if (replace[i] && !matches(files[i], OLD_SIZE[i], OLD_HASH[i], buffer)) {
                    throw new IOException("Во время обновления изменился " + files[i].getName());
                }
            }
            // Переименование в одной папке атомарно для каждого файла.
            for (int i = 0; i < EXT.length; i++) {
                if (replace[i]) {
                    Os.rename(temp[i].getAbsolutePath(), files[i].getAbsolutePath());
                    temp[i] = null;
                }
            }
        } finally {
            for (File file : temp) {
                if (file != null) {
                    file.delete();
                }
            }
        }
    }
}
