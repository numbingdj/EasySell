package com.easysell.paymentadmin;

import com.easysell.BuildConfig;

import okhttp3.OkHttpClient;
import okhttp3.logging.HttpLoggingInterceptor;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class PaymentAdminClient {

    private static volatile PaymentAdminApi api;

    private PaymentAdminClient() {
    }

    public static PaymentAdminApi getApi() {
        if (api == null) {
            synchronized (PaymentAdminClient.class) {
                if (api == null) {
                    HttpLoggingInterceptor logger = new HttpLoggingInterceptor();
                    logger.setLevel(BuildConfig.DEBUG
                            ? HttpLoggingInterceptor.Level.BODY
                            : HttpLoggingInterceptor.Level.NONE);

                    OkHttpClient client = new OkHttpClient.Builder()
                            .addInterceptor(logger)
                            .build();

                    Retrofit retrofit = new Retrofit.Builder()
                            .baseUrl(BuildConfig.PAYMENT_API_BASE_URL)
                            .client(client)
                            .addConverterFactory(GsonConverterFactory.create())
                            .build();

                    api = retrofit.create(PaymentAdminApi.class);
                }
            }
        }
        return api;
    }
}
