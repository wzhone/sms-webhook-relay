package one.wzh.smswebhookrelay;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Telephony;

import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mockito;

@RunWith(AndroidJUnit4.class)
public class SmsReceiverTest {

    Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();

    @Before
    public void clearSharedPrefs() {
        SharedPreferences.Editor editor = this.getEditor();
        editor.clear();
        editor.commit();
    }

    @Test
    public void testEmptyConfig() {
        SmsBroadcastReceiver receiver = this.getSmsReceiver();
        receiver.onReceive(appContext, this.getIntent());

        Mockito.verify(receiver, Mockito.times(0))
                .callWebHook(
                        Mockito.any(ForwardingConfig.class),
                        Mockito.anyString(),
                        Mockito.anyString(),
                        Mockito.anyString()
                );
    }

    @Test
    public void testSmsPassedToWebhookByWildcard() {
        this.setPhoneConfig(appContext, appContext.getString(R.string.asterisk));
        SmsBroadcastReceiver receiver = this.getSmsReceiver();
        receiver.onReceive(appContext, this.getIntent());

        Mockito.verify(receiver, Mockito.times(1))
                .callWebHook(
                        Mockito.any(ForwardingConfig.class),
                        Mockito.anyString(),
                        Mockito.anyString(),
                        Mockito.anyString()
                );
    }

    @Test
    public void testSmsPassedToWebhookByNumber() {
        this.setPhoneConfig(appContext, "650555");
        SmsBroadcastReceiver receiver = this.getSmsReceiver();
        receiver.onReceive(appContext, this.getIntent());

        Mockito.verify(receiver, Mockito.times(1))
                .callWebHook(
                        Mockito.any(ForwardingConfig.class),
                        Mockito.anyString(),
                        Mockito.anyString(),
                        Mockito.anyString()
                );
    }

    @Test
    public void testAllMatchingConfigsReceiveSms() {
        this.setPhoneConfig(appContext, "650555");
        this.setPhoneConfig(appContext, "1111");
        SmsBroadcastReceiver receiver = this.getSmsReceiver();
        receiver.onReceive(appContext, this.getIntent());

        Mockito.verify(receiver, Mockito.times(2))
                .callWebHook(
                        Mockito.any(ForwardingConfig.class),
                        Mockito.anyString(),
                        Mockito.anyString(),
                        Mockito.anyString()
                );
    }

    @Test
    public void testAlphanumericSenderTextSearch() {
        SmsBroadcastReceiver receiver = new SmsBroadcastReceiver();

        org.junit.Assert.assertTrue(receiver.matchesSender("PAYPAL", "PAY"));
        org.junit.Assert.assertTrue(receiver.matchesSender("PAYPAL", "paypal"));
        org.junit.Assert.assertTrue(receiver.matchesSender("PAYPAL", appContext.getString(R.string.asterisk)));
        org.junit.Assert.assertFalse(receiver.matchesSender("PAYPAL", "BANK"));
    }

    @Test
    public void testSmsNotPassedToWebhook() {
        this.setPhoneConfig(appContext, "999999");
        SmsBroadcastReceiver receiver = this.getSmsReceiver();
        receiver.onReceive(appContext, this.getIntent());

        Mockito.verify(receiver, Mockito.times(0))
                .callWebHook(
                        Mockito.any(ForwardingConfig.class),
                        Mockito.anyString(),
                        Mockito.anyString(),
                        Mockito.anyString()
                );
    }

    @Test
    public void testMultiplePdus() {
        this.setPhoneConfig(appContext, appContext.getString(R.string.asterisk));
        SmsBroadcastReceiver receiver = this.getSmsReceiver();
        receiver.onReceive(appContext, this.getIntentMultiPdus());

        Mockito.verify(receiver, Mockito.times(1))
                .callWebHook(
                        Mockito.any(ForwardingConfig.class),
                        Mockito.anyString(),
                        Mockito.anyString(),
                        Mockito.anyString()
                );
    }

    private void setPhoneConfig(Context context, String phone) {
        SharedPreferences.Editor editor = this.getEditor();
        editor.putString(phone, "test");
        editor.commit();
    }

    private SharedPreferences.Editor getEditor() {
        SharedPreferences sharedPref = appContext.getSharedPreferences(
                appContext.getString(R.string.key_phones_preference),
                Context.MODE_PRIVATE
        );
        return sharedPref.edit();
    }

    private Intent getIntent() {
        Intent intent = new Intent(Telephony.Sms.Intents.SMS_RECEIVED_ACTION);
        intent.putExtra("pdus", this.getTestPdu());
        return intent;
    }

    private Intent getIntentMultiPdus() {
        Intent intent = new Intent(Telephony.Sms.Intents.SMS_RECEIVED_ACTION);
        intent.putExtra("pdus", this.getTestMultiplePdu());
        return intent;
    }

    private SmsBroadcastReceiver getSmsReceiver() {
        SmsBroadcastReceiver receiver = Mockito.mock(SmsBroadcastReceiver.class);
        Mockito.doCallRealMethod()
                .when(receiver).onReceive(Mockito.any(Context.class), Mockito.any(Intent.class));
        Mockito.doNothing().when(receiver)
                .callWebHook(
                        Mockito.any(ForwardingConfig.class),
                        Mockito.anyString(),
                        Mockito.anyString(),
                        Mockito.anyString()
                );

        return receiver;
    }

    private byte[][] getTestPdu() {
        String pdu = "07914151551512f2040B916105551511f100006060605130308A04D4F29C0E";
        byte[][] pdus = new byte[1][];
        pdus[0] = hexToByteArray(pdu);

        return pdus;
    }

    private byte[][] getTestMultiplePdu() {
        String pdu = "07914151551512f2040B916105551511f100006060605130308A04D4F29C0E";

        byte[][] pdus = new byte[2][];
        pdus[0] = hexToByteArray(pdu);
        pdus[1] = hexToByteArray(pdu);

        return pdus;
    }

    private byte[] hexToByteArray(String hex) {
        hex = hex.length() % 2 != 0 ? "0" + hex : hex;

        byte[] b = new byte[hex.length() / 2];

        for (int i = 0; i < b.length; i++) {
            int index = i * 2;
            int v = Integer.parseInt(hex.substring(index, index + 2), 16);
            b[i] = (byte) v;
        }
        return b;
    }
}
