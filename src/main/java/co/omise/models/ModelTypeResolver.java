package co.omise.models;

import co.omise.models.schedules.ChargeSchedule;
import co.omise.models.schedules.Occurrence;
import co.omise.models.schedules.Schedule;
import co.omise.models.schedules.TransferSchedule;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.DatabindContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.jsontype.impl.TypeIdResolverBase;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

class ModelTypeResolver extends TypeIdResolverBase {
    // Built once while the class is initialized: the JVM makes that thread-safe, so every thread
    // sees the complete maps. A lazily filled static map could be read while still empty.
    private static final Map<String, Class> KNOWN_TYPES;
    private static final Map<Class, String> KNOWN_IDS;

    static {
        Map<String, Class> types = new HashMap<>();
        types.put("account", Account.class);
        types.put("balance", Balance.class);
        types.put("bank_account", BankAccount.class);
        types.put("card", Card.class);
        types.put("charge", Charge.class);
        types.put("scheduled_charge", ChargeSchedule.class);
        types.put("scheduled_transfer", TransferSchedule.class);
        types.put("customer", Customer.class);
        types.put("dispute", Dispute.class);
        types.put("event", Event.class);
        types.put("link", Link.class);
        types.put("refund", Refund.class);
        types.put("recipient", Recipient.class);
        types.put("schedule", Schedule.class);
        types.put("occurrence", Occurrence.class);
        types.put("token", Token.class);
        types.put("transaction", Transaction.class);
        types.put("transfer", Transfer.class);
        types.put("source", Source.class);
        types.put("receipt", Receipt.class);
        types.put("forex", Forex.class);
        types.put("capability", Capability.class);
        types.put("payment_method", PaymentMethod.class);
        types.put("barcode", Barcode.class);
        types.put("document", Document.class);
        types.put("webhook_delivery", WebhookDelivery.class);

        Map<Class, String> ids = new HashMap<>();
        for (Map.Entry<String, Class> entry : types.entrySet()) {
            ids.put(entry.getValue(), entry.getKey());
        }

        KNOWN_TYPES = Collections.unmodifiableMap(types);
        KNOWN_IDS = Collections.unmodifiableMap(ids);
    }

    static Map<String, Class> getKnownTypes() {
        return KNOWN_TYPES;
    }

    @Override
    public JsonTypeInfo.Id getMechanism() {
        return JsonTypeInfo.Id.CUSTOM;
    }

    @Override
    public String idFromValue(Object value) {
        return idFromValueAndType(value, value.getClass());
    }

    @Override
    public String idFromValueAndType(Object value, Class<?> suggestedType) {
        return KNOWN_IDS.get(suggestedType);
    }

    @Override
    public JavaType typeFromId(DatabindContext context, String id) {
        Class klass = KNOWN_TYPES.get(id);
        if (klass == null) {
            return null;
        }

        JavaType[] typeArgs = klass.equals(Event.class) ?
                new JavaType[]{context.getTypeFactory().constructSimpleType(Model.class, new JavaType[]{})} :
                new JavaType[]{};

        return context.getTypeFactory().constructSimpleType(klass, typeArgs);
    }
}