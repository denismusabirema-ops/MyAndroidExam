package com.example.a24rp01094.config;

public final class ApiConfig {
    private ApiConfig() {}

    public static final String BASE_URL = "http://172.16.0.224/24RP01094/backend/";

    public static final String LOGIN = BASE_URL + "login.php";
    public static final String DASHBOARD_SUMMARY = BASE_URL + "dashboard_summary.php";
    public static final String JOBS_LIST = BASE_URL + "jobs_list.php";
    public static final String JOB_SUBMIT = BASE_URL + "job_submit.php";
    public static final String JOB_EDIT = BASE_URL + "job_edit.php";
    public static final String JOB_CANCEL = BASE_URL + "job_cancel.php";
    public static final String JOB_STATUS = BASE_URL + "job_status.php";
    public static final String JOB_PDF = BASE_URL + "job_pdf.php";
    public static final String REGISTER_REQUESTER = BASE_URL + "register_requester.php";
    public static final String CHANGE_PASSWORD = BASE_URL + "change_password.php";
    public static final String FORGOT_PASSWORD = BASE_URL + "forgot_password.php";

    public static final int CONNECT_TIMEOUT_MS = 12000;
    public static final int READ_TIMEOUT_MS = 25000;
    public static final long MAX_PDF_BYTES = 10L * 1024L * 1024L;
}
