#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static FILE *out;
static int fixture;
static int identity = 1000000;
static int last_identity;
static char abend[5] = "";
static char current_table[32];
static char binds[64][256];
static int bind_count;
static const char *table_name(const char *code) {
    if (!strncmp(code, "P", 1)) return "POLICY";
    if (!strncmp(code, "E", 1)) return "ENDOWMENT";
    if (!strncmp(code, "H", 1)) return "HOUSE";
    if (!strncmp(code, "M", 1)) return "MOTOR";
    if (!strncmp(code, "U", 1)) return "CUSTOMER";
    return "COMMERCIAL";
}
static const char *column_name(const char *code) {
    static const char *codes[] = {"PN","CN","ID","XD","PT","LC","BR","RR","PY","WP","EQ","MF","FN","TM","SA","LA","PD","BD","VA","HN","HM","PC","MK","MD","RN","CO","CC","YM","PM","AC","AD","LT","LG","CU","PR","FP","FR","CP","CR","DP","DR","TP","TR","ST","RJ","QD","SD","ND","ZP","LN","LW","F1","F2","DB","PH","EA"};
    static const char *names[] = {"POLICYNUMBER","CUSTOMERNUMBER","ISSUEDATE","EXPIRYDATE","POLICYTYPE","LASTCHANGED","BROKERID","BROKERSREFERENCE","PAYMENT","WITHPROFITS","EQUITIES","MANAGEDFUND","FUNDNAME","TERM","SUMASSURED","LIFEASSURED","PADDINGDATA","BEDROOMS","VALUE","HOUSENAME","HOUSENUMBER","POSTCODE","MAKE","MODEL","REGNUMBER","COLOUR","CC","YEAROFMANUFACTURE","PREMIUM","ACCIDENTS","ADDRESS","LATITUDE","LONGITUDE","CUSTOMER","PROPTYPE","FIREPERIL","FIREPREMIUM","CRIMEPERIL","CRIMEPREMIUM","FLOODPERIL","FLOODPREMIUM","WEATHERPERIL","WEATHERPREMIUM","STATUS","REJECTREASON","REQUESTDATE","STARTDATE","RENEWALDATE","ZIPCODE","LATITUDEN","LONGITUDEW","FIRSTNAME","LASTNAME","DATEOFBIRTH","PHONEMOBILE","PHONEHOME","EMAILADDRESS"};
    size_t i;
    for (i = 0; i < sizeof(codes) / sizeof(codes[0]); i++)
        if (!strncmp(code, codes[i], 2)) return names[i];
    return code;
}

static void open_output(void) {
    if (!out) {
        const char *name = getenv("AIRLIFT_OUTPUT");
        out = fopen(name && *name ? name : "airlift-output.tsv", "a");
    }
}
static int fixed_number(const char *p, int bytes) {
    int v = 0;
    int i;
    for (i = 0; i < bytes; i++) v = (v << 8) | (unsigned char)p[i];
    if (bytes < 4 && (unsigned char)p[0] & 0x80)
        v |= (int)(0xffffffffu << (bytes * 8));
    return v;
}
static void put_number(char *p, int bytes, int value) {
    int i;
    for (i = bytes - 1; i >= 0; i--) {
        p[i] = (unsigned char)value;
        value >>= 8;
    }
}
static void copy_fixed(char *dst, size_t cap, const char *src, size_t n) {
    size_t i;
    if (n >= cap) n = cap - 1;
    for (i = 0; i < n; i++) sprintf(dst + i * 2, "%02x", (unsigned char)src[i]);
    dst[n * 2] = 0;
}
static void append_text(char *dst, size_t cap, size_t *length, const char *src) {
    while (*src && *length + 1 < cap) dst[(*length)++] = *src++;
    dst[*length] = 0;
}
static void save_bind(const char *table, const char *column, const char *item) {
    size_t length = 0;
    char *dst = binds[bind_count++];
    append_text(dst, sizeof(binds[0]), &length, table);
    append_text(dst, sizeof(binds[0]), &length, ".");
    append_text(dst, sizeof(binds[0]), &length, column);
    append_text(dst, sizeof(binds[0]), &length, "\t");
    append_text(dst, sizeof(binds[0]), &length, item);
}
static int width_for(const char *table, const char *column) {
    if (!strncmp(column, "CUSTOMERNUMBER", 14) || !strncmp(column, "BROKERID", 8) ||
        !strncmp(column, "PAYMENT", 7) || !strncmp(column, "POLICYNUMBER", 12)) return 4;
    if (!strncmp(column, "TERM", 4) || !strstr(column, "PERIL")) return 2;
    if (!strncmp(column, "VALUE", 5) || !strstr(column, "PREMIUM") ||
        !strstr(column, "ACCIDENTS") || !strncmp(column, "STATUS", 6)) return 4;
    if (!strncmp(table, "ENDOWMENT", 9) && !strncmp(column, "PADDINGDATA", 11)) return 0;
    if (!strncmp(column, "POLICYTYPE", 10)) return 1;
    return 64;
}
void airbegin(const char *n) {
    int i;
    fixture = 0;
    for (i = 0; i < 4; i++)
        if (n[i] >= '0' && n[i] <= '9') fixture = fixture * 10 + n[i] - '0';
    bind_count = 0;
    abend[0] = 0;
}
void airresult(const char *n, const char *rc, const char *policy) {
    int i;
    open_output();
    fprintf(out, "RESULT\t%.*s\t%.*s\t%.*s\t%s\n", 4, n, 2, rc, 10, policy, abend);
    for (i = 0; i < bind_count; i++) fprintf(out, "BIND\t%d\t%s\n", fixture, binds[i]);
    fflush(out);
}
void cicsabend(const char *code) { memcpy(abend, code, 4); abend[4] = 0; }
void cicsasktime(int *v) { put_number((char *)v, 4, 0); }
void cicsformattime(int *v, char *date, char *time) {
    (void)v; memcpy(date, "01012024", 8); memcpy(time, "000000", 6);
}
void cicsgetcounter(const char *name, const char *pool, int *value, int *resp) {
    (void)name; (void)pool;
    put_number((char *)value, 4, 100000001 + fixture);
    put_number((char *)resp, 4, 0);
}
void sqlput(const char *table, const char *column, const char *type, const void *value) {
    char item[256], val[180];
    int width;
    table = table_name(table);
    column = column_name(column);
    strncpy(current_table, table, sizeof(current_table) - 1);
    current_table[sizeof(current_table) - 1] = 0;
    if (type[0] == 'D' || type[0] == 'T') snprintf(val, sizeof(val), "%s", type[0] == 'D' ? "DEFAULT" : "CURRENT");
    else if (type[0] == 'V') {
        int n = fixed_number(value, 2);
        copy_fixed(val, sizeof(val) / 2, (const char *)value + 2, n);
        snprintf(item, sizeof(item), "%s=%d:%s", column, n, val);
        save_bind(table, column, item);
        return;
    } else if (type[0] == 'I') {
        width = width_for(table, column);
        snprintf(val, sizeof(val), "%d", fixed_number(value, width));
    } else {
        width = width_for(table, column);
        if (width == 0) width = 1;
        copy_fixed(val, sizeof(val) / 2, value, width);
    }
    {
        size_t item_length = 0;
        item[0] = 0;
        append_text(item, sizeof(item), &item_length, column);
        append_text(item, sizeof(item), &item_length, "=");
        append_text(item, sizeof(item), &item_length, val);
    }
    save_bind(table, column, item);
}
void sqlexec(const char *table, int *sqlcode) {
    int customer = 0, i;
    table = table_name(table);
    for (i = 0; i < bind_count; i++)
        if (strstr(binds[i], ".CUSTOMERNUMBER\tCUSTOMERNUMBER="))
            customer = atoi(strrchr(binds[i], '=') + 1);
    {
        int result = (customer && (customer < 100000001 || customer > 100000100)) ? -530 : 0;
        put_number((char *)sqlcode, 4, result);
        if (result == 0 && !strncmp(table, "POLICY", 6)) last_identity = ++identity;
    }
    open_output();
    fprintf(out, "SQL\t%d\t%s\t%d\n", fixture, table, fixed_number((const char *)sqlcode, 4));
}
void sqlidentity(int *value) { put_number((char *)value, 4, last_identity); }
void sqltimestamp(char *value) { memcpy(value, "2024-01-01-00.00.00.000000", 26); }

/* GnuCOBOL normally lowercases CALL literals; aliases keep direct C linking portable. */
void AIRBEGIN(const char *v) { airbegin(v); } void AIRRESULT(const char *a,const char*b,const char*c){airresult(a,b,c);}
void CICSABEND(const char *v){cicsabend(v);} void CICSASKTIME(int *v){cicsasktime(v);}
void CICSFORMATTIME(int*a,char*b,char*c){cicsformattime(a,b,c);}
void CICSGETCOUNTER(const char*a,const char*b,int*c,int*d){cicsgetcounter(a,b,c,d);}
void CGET(const char*a,const char*b,int*c,int*d){cicsgetcounter(a,b,c,d);}
void SQLPUT(const char*a,const char*b,const char*c,const void*d){sqlput(a,b,c,d);}
void SQLEXEC(const char*a,int*b){sqlexec(a,b);} void SQLIDENTITY(int*a){sqlidentity(a);}
void SQLTIMESTAMP(char*a){sqltimestamp(a);}
