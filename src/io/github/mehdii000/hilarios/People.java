package io.github.mehdii000.hilarios;

import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.*;
import android.net.Uri;
import android.provider.ContactsContract;
import android.util.Log;
import java.io.File;
import java.io.InputStream;
import java.util.*;

/**
 * The contacts, for the search and for nothing else. Looked up while somebody types, forgotten when the search closes,
 * never stored, logged or sent. The names are in memory from the moment the search opens until it closes. They are
 * never stored, never written to the log and never leave the phone; numbers and faces are only looked up for the few
 * people that are on the screen.
 */
final class People {
  static final class Person {
    final long id;
    final String key, name, letters;
    final Source.Name of;
    final boolean number, star;
    /** looked up when he or she is shown */
    boolean asked;
    volatile Bitmap face;
    volatile String tel;
    /** the chat in WhatsApp, if there is one */
    volatile Uri chat;
    private Source.Hit hit;

    Person(long id, String key, String name, boolean number, boolean star) {
      this.id = id;
      this.key = key;
      this.name = name;
      this.number = number;
      this.star = star;
      of = new Source.Name(Library.plain(name), Library.plain(name));
      StringBuilder s = new StringBuilder();
      for (String w : name.trim().split("\\s+"))
        if (!w.isEmpty() && s.length() < 2 && Character.isLetter(w.charAt(0)))
          s.append(Character.toUpperCase(w.charAt(0)));
      letters = s.toString();
    }
  }

  private static volatile List<Person> all = List.of();

  static boolean may(Context c) {
    File x = c.getExternalFilesDir(null);
    return c.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        && (x == null || !new File(x, "no-people").exists());
  }

  /** Slow. True if there is anybody. run = the search that asks: if it has been closed meanwhile, nothing is kept. */
  static boolean load(Context c, int run) {
    if (!may(c)) {
      forget();
      return false;
    }
    List<Person> l = new ArrayList<>();
    try (Cursor q = c.getContentResolver().query(ContactsContract.Contacts.CONTENT_URI,
             new String[] {"_id", "lookup", "display_name", "has_phone_number", "starred"}, null, null, null)) {
      while (q != null && q.moveToNext() && l.size() < 5000) {
        String n = q.getString(2);
        if (n != null && !n.isBlank())
          l.add(new Person(q.getLong(0), q.getString(1), n.trim(), q.getInt(3) != 0, q.getInt(4) != 0));
      }
    } catch (RuntimeException e) {
      Log.w("HilariOS", "no contacts: " + e.getClass().getSimpleName());
      return false;
    }
    synchronized (Scene.class) {
      if (!Find.on || run != Find.run) return false;
      all = l;
    }
    return !l.isEmpty();
  }

  static void forget() { all = List.of(); }

  static void find(Source.Ask q, List<Source.Hit> to) {
    if (q.flat.length() < 2) return;
    for (Person p : all) {
      float f = Source.fit(q, p.of, true);
      if (f <= 0) continue;
      if (p.hit == null) {
        p.hit = new Source.Hit(Source.Hit.PERSON, "person " + p.id, p.name);
        p.hit.who = p;
      }
      p.hit.fit = f;
      p.hit.score = f * .94f + (p.star ? .05f : 0) - (p.number ? 0 : .08f);
      to.add(p.hit);
    }
  }

  /**
   * Slow: number, face and chat of somebody who is on the screen. What comes back puts them there, on the main thread
   * right before the next picture: no button can be pressed before it is seen.
   */
  static Runnable more(Context c, Person p) {
    ContentResolver r = c.getContentResolver();
    String tel = null;
    Uri chat = null;
    Bitmap face = null;
    try (Cursor q = r.query(ContactsContract.Data.CONTENT_URI,
             new String[] {"_id", "mimetype", "data1", "is_super_primary", "data2"}, "contact_id=?",
             new String[] {"" + p.id}, null)) {
      int best = -1;
      while (q != null && q.moveToNext()) {
        String m = q.getString(1);
        if (ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE.equals(m)) {
          int w = q.getInt(3) != 0 ? 2 : q.getInt(4) == ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE ? 1 : 0;
          if (w > best && q.getString(2) != null) {
            best = w;
            tel = q.getString(2);
          }
        } else if (m != null && m.startsWith("vnd.android.cursor.item/vnd.com.whatsapp") && m.endsWith(".profile")
            && (chat == null || m.contains("w4b")))
          chat = ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI, q.getLong(0));
      }
    } catch (RuntimeException e) {
      Log.w("HilariOS", "contact: " + e.getClass().getSimpleName());
    }
    try (InputStream i = ContactsContract.Contacts.openContactPhotoInputStream(r, uri(p), false)) {
      Bitmap b = i == null ? null : BitmapFactory.decodeStream(i);
      if (b != null) {
        int s = 152, n = Math.min(b.getWidth(), b.getHeight());
        Bitmap o = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas k = new Canvas(o);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        BitmapShader x = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix t = new Matrix();
        t.setTranslate((n - b.getWidth()) / 2f, (n - b.getHeight()) / 2f);
        t.postScale(s / (float) n, s / (float) n);
        x.setLocalMatrix(t);
        q.setShader(x);
        k.drawCircle(s / 2f, s / 2f, s / 2f, q);
        o.prepareToDraw();
        face = o;
      }
    } catch (Exception e) {
    }
    String number = tel;
    Uri talk = chat;
    Bitmap look = face;
    return () -> {
      p.tel = number;
      p.chat = talk;
      p.face = look;
    }; // all at once: a button never changes its number under the finger
  }

  private static Uri uri(Person p) { return ContactsContract.Contacts.getLookupUri(p.id, p.key); }

  static Intent card(Person p) { return new Intent(Intent.ACTION_VIEW, uri(p)); }

  /** The number stands ready; calling is up to the finger. */
  static Intent call(Person p) { return new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", p.tel, null)); }

  static Intent write(Person p) {
    return p.chat != null ? new Intent(Intent.ACTION_VIEW, p.chat)
                          : new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", p.tel, null));
  }

  private People() {}
}
