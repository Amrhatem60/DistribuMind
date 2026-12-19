"""Launch the accepted release in the existing guarded local Mock OTP profile."""
import socket
import sys
import or_workspace as priority
import priority_release_acceptance as release
import forecast_v2_acceptance as fixtures
from phase_e import SUPER
import ai_acceptance as ai

BUILD_POINTER = 'academic-presentation-otp-build.txt'
RUN_PREFIX = 'academic-presentation-otp-'
ADDITIONAL_VERSIONS = (44,45,46)
MOCK_OTP = True
restore_disposable = release.restore_disposable
check_legacy_login = release.check_legacy_login
add_fixtures = release.add_fixtures
configure_environment = release.configure_environment
check_resources = release.check_resources

def start_services(run, env, support):
    check_resources(run, 'before presentation services')
    env['JAVA_TOOL_OPTIONS'] = '-Xms32m -Xmx512m -XX:ActiveProcessorCount=2 -XX:ReservedCodeCacheSize=64m -XX:+UseSerialGC'
    ai.AI_PORT = 18106
    ai.AI = 'http://127.0.0.1:18106'
    return ai.start_services(run, env, support)

def populate_preview(sql, password, run):
    (run/'otp-accounts.txt').write_text(f'Manager: {fixtures.MANAGER}\nPurchasing: {fixtures.BUYER}\nUse the Mock OTP displayed on the local sign-in screen.\n', encoding='utf8')

def preview_instructions(run):
    print(f'Open {priority.UI}/login. Mock OTP identities: {run / "otp-accounts.txt"}. Get the sign-in code on screen; Ctrl+C stops this preview.', flush=True)

if __name__ == '__main__':
    print(check_resources(), flush=True)
    assert '--fresh' in sys.argv and '--preview' in sys.argv
    priority.DB_PORT,priority.API_PORT,priority.UI_PORT,priority.CHROME_PORT = 55489,18889,15889,19889
    priority.API,priority.UI = 'http://127.0.0.1:18889','http://127.0.0.1:15889'
    with socket.socket() as listener:
        listener.bind(('127.0.0.1',18106))
    try: priority.main(sys.modules[__name__])
    except KeyboardInterrupt: pass
