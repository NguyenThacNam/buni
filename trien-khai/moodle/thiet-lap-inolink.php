<?php
// Thiết lập Moodle cho InoLink LMS: cài đặt chung, auth_userkey, 2 dịch vụ web, tài khoản + vai trò dịch vụ, token.
// Danh sách hàm và quyền khớp docs/moodle-cau-hinh.md. Thêm hàm Moodle mới vào code thì thêm vào đây.
//
// Chạy lại nhiều lần vẫn an toàn: thứ gì có rồi thì giữ, chỉ bổ sung cái còn thiếu. Token đã có thì không tạo lại.
// Không chứa bí mật nào; token mới in ra đúng MỘT dòng "TOKEN=...", script bash bao ngoài bắt lấy cất vào file.
//
// Chạy trên VPS (Moodle 5.3, $CFG->dirroot = .../public):
//   sudo -u www-data php thiet-lap-inolink.php --ip=<IP máy chủ chạy backend>

define('CLI_SCRIPT', true);
require('/var/www/moodle/config.php');
require_once($CFG->libdir . '/clilib.php');

[$opt] = cli_get_params(['ip' => '']);
if (empty($opt['ip'])) {
    cli_error('Thieu --ip=<IP may chu backend>, vi du --ip=103.200.23.34');
}
$ipBackend = $opt['ip'];

$sys = context_system::instance();
// Tạo vai trò, gán quyền, cấp token đều cần quyền quản trị.
\core\session\manager::set_user(get_admin());

function bao(string $s): void {
    echo "  $s\n";
}

// Hàm gọi bằng token dịch vụ của backend (việc quản trị). Quét từ code 01/12/2026.
$hamBackend = [
    'auth_userkey_request_login_url',
    'core_completion_get_activities_completion_status',
    'core_course_get_categories',
    'core_course_get_contents',
    'core_course_get_courses',
    'core_course_get_courses_by_field',
    'core_enrol_get_enrolled_users',
    'core_enrol_get_users_courses',
    'core_user_create_users',
    'core_user_get_users',
    'core_user_get_users_by_field',
    'core_user_update_users',
    'core_webservice_get_site_info',
    'enrol_manual_enrol_users',
    'enrol_manual_unenrol_users',
    'mod_attendance_add_attendance',
    'mod_attendance_add_session',
    'mod_attendance_get_sessions',
    'mod_attendance_remove_session',
    'mod_attendance_update_user_status',
    'mod_page_get_pages_by_courses',
    'mod_quiz_get_quizzes_by_courses',
    'mod_quiz_get_user_best_grade',
];

// Hàm gọi bằng token của chính học viên (dịch vụ buni_login): mọi việc phải ghi dưới tên người học.
$hamHocVien = [
    'core_webservice_get_site_info',
    'core_calendar_get_action_events_by_timesort',
    'core_completion_update_activity_completion_status_manually',
    'core_course_get_contents',
    'core_message_mark_notification_read',
    'message_popup_get_popup_notifications',
    'mod_attendance_update_user_status',
    'mod_forum_get_discussion_posts',
    'mod_forum_get_forum_discussions',
    'mod_forum_get_forums_by_courses',
    'mod_page_view_page',
    'mod_resource_view_resource',
    'mod_url_view_url',
    'mod_quiz_view_quiz',
    'mod_quiz_get_quizzes_by_courses',
    'mod_quiz_get_quiz_access_information',
    'mod_quiz_get_user_quiz_attempts',
    'mod_quiz_get_user_best_grade',
    'mod_quiz_start_attempt',
    'mod_quiz_get_attempt_data',
    'mod_quiz_get_attempt_access_information',
    'mod_quiz_view_attempt',
    'mod_quiz_save_attempt',
    'mod_quiz_process_attempt',
    'mod_quiz_get_attempt_review',
];

// Quyền thêm cho vai trò dịch vụ, ngoài những quyền Moodle tự ghi trong khai báo của từng hàm.
// Hàm tự khai chưa đủ: backend xem MỌI khóa (không ghi danh), xem người khác, tải file của mọi khóa.
// Máy cũ từng vấp nopermissions vì thiếu đúng mấy quyền này.
$quyenThem = [
    'webservice/rest:use',
    'auth/userkey:generatekey',
    'enrol/manual:enrol',
    'enrol/manual:unenrol',
    'moodle/role:assign',
    'moodle/user:create',
    'moodle/user:update',
    'moodle/user:viewdetails',
    'moodle/user:viewhiddendetails',
    'moodle/user:viewalldetails',
    'moodle/course:view',
    'moodle/course:viewhiddencourses',
    'moodle/course:viewhiddenactivities',
    'moodle/course:viewhiddensections',
    'moodle/course:viewparticipants',
    'moodle/course:update',
    'moodle/course:manageactivities',
    'moodle/category:viewhiddencategories',
    'moodle/site:accessallgroups',
    'moodle/grade:viewall',
    'gradereport/user:view',
    'mod/quiz:viewreports',
    'report/progress:view',
    'mod/resource:view',
    'mod/page:view',
    'mod/url:view',
    'mod/folder:view',
    'mod/attendance:view',
    'mod/attendance:addinstance',
    'mod/attendance:manageattendances',
    'mod/attendance:takeattendances',
    'mod/attendance:changeattendances',
    'mod/attendance:viewreports',
];

// ─────────────────────────────────────────────────────────────
echo "== 1. Cai dat chung ==\n";
set_config('enablewebservices', 1);
set_config('webserviceprotocols', 'rest');
set_config('enablecompletion', 1);
// Trang học InoLink nhúng trình phát SCORM/H5P của Moodle trong khung.
set_config('allowframembedding', 1);
// Không cho tự đăng ký: trung tâm cấp tài khoản.
set_config('registerauth', '');

$dsAuth = array_values(array_filter(explode(',', (string)($CFG->auth ?? ''))));
foreach (['webservice', 'userkey'] as $a) {
    if (!in_array($a, $dsAuth, true)) {
        $dsAuth[] = $a;
    }
}
set_config('auth', implode(',', $dsAuth));
bao('xac thuc dang bat: ' . implode(',', $dsAuth));

// auth_userkey: đối chiếu theo username; vé sống 60 giây (khung nhúng dùng ngay).
// "IP restriction" của plugin để TẮT: nó đòi backend gửi IP của học viên, backend chưa làm (xem docs mục 6).
set_config('mappingfield', 'username', 'auth_userkey');
set_config('iprestriction', 0, 'auth_userkey');
set_config('createuser', 0, 'auth_userkey');
set_config('updateuser', 0, 'auth_userkey');
set_config('keylifetime', 60, 'auth_userkey');
bao('auth_userkey: mappingfield=username, iprestriction=0, keylifetime=60');

// ─────────────────────────────────────────────────────────────
echo "== 2. Dich vu web ==\n";

function dichVu(string $shortname, string $ten, int $chiNguoiDuocCap, int $taiTep, array $ham): stdClass {
    global $DB;
    $s = $DB->get_record('external_services', ['shortname' => $shortname]);
    if (!$s) {
        $s = (object)[
            'name' => $ten, 'shortname' => $shortname, 'enabled' => 1, 'requiredcapability' => '',
            'restrictedusers' => $chiNguoiDuocCap, 'component' => null, 'timecreated' => time(),
            'timemodified' => time(), 'downloadfiles' => $taiTep, 'uploadfiles' => 0,
        ];
        $s->id = $DB->insert_record('external_services', $s);
        bao("tao moi dich vu $shortname");
    } else {
        $s->enabled = 1;
        $s->restrictedusers = $chiNguoiDuocCap;
        $s->downloadfiles = $taiTep;
        $s->timemodified = time();
        $DB->update_record('external_services', $s);
        bao("dich vu $shortname da co, cap nhat cai dat");
    }
    $thieu = 0;
    foreach ($ham as $f) {
        if (!$DB->record_exists('external_functions', ['name' => $f])) {
            bao("!! KHONG CO HAM $f tren Moodle nay (plugin chua cai?)");
            $thieu++;
            continue;
        }
        if (!$DB->record_exists('external_services_functions', ['externalserviceid' => $s->id, 'functionname' => $f])) {
            $DB->insert_record('external_services_functions', ['externalserviceid' => $s->id, 'functionname' => $f]);
        }
    }
    $co = $DB->count_records('external_services_functions', ['externalserviceid' => $s->id]);
    bao("$shortname: $co ham trong dich vu" . ($thieu ? ", $thieu ham KHONG ton tai" : ''));
    return $s;
}

// Backend: chỉ tài khoản dịch vụ được dùng; được tải tệp (proxy PDF/video qua webservice/pluginfile.php).
$dvBackend = dichVu('inolink_backend', 'InoLink Backend', 1, 1, $hamBackend);
// Học viên: ai đăng nhập đúng mật khẩu cũng xin được token của chính mình (login/token.php?service=buni_login).
$dvHocVien = dichVu('buni_login', 'InoLink Hoc vien', 0, 0, $hamHocVien);

// ─────────────────────────────────────────────────────────────
echo "== 3. Tai khoan + vai tro dich vu ==\n";

$u = $DB->get_record('user', ['username' => 'inolink_ws', 'deleted' => 0]);
if (!$u) {
    // auth=webservice: tài khoản này chỉ dùng được qua token, không đăng nhập web được.
    // Moodle 5.3 chuyen ham tao nguoi dung sang \core_user::create_user (user_create_user cu da bo).
    // updatepassword=false: luu nguyen chuoi bam ngau nhien, khong ai biet mat khau.
    $id = \core_user::create_user((object)[
        'username' => 'inolink_ws', 'auth' => 'webservice', 'confirmed' => 1,
        'mnethostid' => $CFG->mnet_localhost_id, 'firstname' => 'InoLink', 'lastname' => 'Web Service',
        'email' => 'ws-noreply@inolink.vn', 'password' => hash_internal_user_password(random_string(40)),
    ], false, false);
    $u = $DB->get_record('user', ['id' => $id], '*', MUST_EXIST);
    bao('tao moi tai khoan inolink_ws');
} else {
    bao('tai khoan inolink_ws da co');
}

$role = $DB->get_record('role', ['shortname' => 'inolinkws']);
if (!$role) {
    $rid = create_role('InoLink Web Service', 'inolinkws',
        'Vai tro cho tai khoan dich vu cua backend InoLink. Tao boi trien-khai/moodle/thiet-lap-inolink.php.');
    set_role_contextlevels($rid, [CONTEXT_SYSTEM]);
    bao('tao moi vai tro inolinkws');
} else {
    $rid = (int)$role->id;
    bao('vai tro inolinkws da co');
}

// Quyền = quyền các hàm backend tự khai + danh sách thêm ở trên.
$quyen = $quyenThem;
foreach ($hamBackend as $f) {
    $caps = $DB->get_field('external_functions', 'capabilities', ['name' => $f]);
    foreach (array_filter(array_map('trim', explode(',', (string)$caps))) as $c) {
        $quyen[] = $c;
    }
}
$quyen = array_unique($quyen);
sort($quyen);
$daGan = 0;
foreach ($quyen as $c) {
    if (!$DB->record_exists('capabilities', ['name' => $c])) {
        bao("bo qua quyen khong ton tai: $c");
        continue;
    }
    assign_capability($c, CAP_ALLOW, $rid, $sys->id, true);
    $daGan++;
}
bao("vai tro inolinkws: $daGan quyen");

if (!user_has_role_assignment($u->id, $rid, $sys->id)) {
    role_assign($rid, $u->id, $sys->id);
}
// Ghi danh học viên = bổ nhiệm vai trò Học viên trong khóa, nên vai trò dịch vụ phải được phép gán vai trò đó.
// enrol_manual_enrol_users trong backend gửi roleid cố định; in ra để đối chiếu.
$student = $DB->get_record('role', ['shortname' => 'student'], '*', MUST_EXIST);
if (!$DB->record_exists('role_allow_assign', ['roleid' => $rid, 'allowassign' => $student->id])) {
    core_role_set_assign_allowed($rid, $student->id);
}
bao("vai tro Hoc vien (student) co id = {$student->id} (backend dang gui roleid=5)");

// Mọi người dùng đã đăng nhập cần 2 quyền này để xin token buni_login của chính mình.
$userRole = $DB->get_record('role', ['shortname' => 'user'], '*', MUST_EXIST);
assign_capability('moodle/webservice:createtoken', CAP_ALLOW, $userRole->id, $sys->id, true);
assign_capability('webservice/rest:use', CAP_ALLOW, $userRole->id, $sys->id, true);
bao('vai tro Nguoi dung da xac thuc: duoc xin token + dung REST');

// ─────────────────────────────────────────────────────────────
echo "== 4. Cap quyen dung dich vu backend + token ==\n";

$su = $DB->get_record('external_services_users', ['externalserviceid' => $dvBackend->id, 'userid' => $u->id]);
if (!$su) {
    $DB->insert_record('external_services_users', [
        'externalserviceid' => $dvBackend->id, 'userid' => $u->id,
        'iprestriction' => $ipBackend, 'validuntil' => null, 'timecreated' => time(),
    ]);
} else {
    $su->iprestriction = $ipBackend;
    $DB->update_record('external_services_users', $su);
}
bao("inolink_ws duoc dung dich vu inolink_backend, chi tu IP $ipBackend");

$tok = $DB->get_record('external_tokens', [
    'userid' => $u->id, 'externalserviceid' => $dvBackend->id, 'tokentype' => EXTERNAL_TOKEN_PERMANENT,
]);
if ($tok) {
    bao('token da co (tao ' . userdate($tok->timecreated) . ", IP $tok->iprestriction) -> khong tao lai, khong in ra");
} else {
    $t = \core_external\util::generate_token(EXTERNAL_TOKEN_PERMANENT, $dvBackend, $u->id, $sys, 0, $ipBackend,
        'InoLink backend');
    echo "TOKEN=$t\n";
    bao("da tao token moi, chi dung duoc tu IP $ipBackend");
}

purge_caches(['muc' => true]);
echo "== XONG ==\n";
