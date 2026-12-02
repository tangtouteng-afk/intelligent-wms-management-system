"""Browser regression for the disposable Compose stack initialized by CI."""
import re
from uuid import uuid4

from playwright.sync_api import expect, sync_playwright

BASE = "http://127.0.0.1:19530"
PICK = BASE + "/#/inventory/pick-application"
BATCH = "B-RAW-261201"


def button(scope, name):
    return scope.get_by_role("button", name=name, exact=True)


def login(browser, username):
    page = browser.new_page(viewport={"width": 1600, "height": 1000})
    page.goto(BASE + "/#/login")
    page.get_by_placeholder("请输入用户名").fill(username)
    page.get_by_placeholder("请输入密码").fill("123456")
    page.get_by_role("button", name=re.compile(r"登\s*录")).click()
    page.wait_for_function("Boolean(localStorage.getItem('wms_v3_token'))")
    page.wait_for_url(lambda url: "/#/login" not in url)
    page.goto(PICK)
    return page


def submit_dialog(page):
    dialog = page.get_by_role("dialog")
    button(dialog, "提交").click()
    expect(dialog).to_be_hidden()


def read_rows(page, endpoint):
    token = page.evaluate("localStorage.getItem('wms_v3_token')")
    response = page.request.get(BASE + "/api/inventory/" + endpoint,
                                headers={"X-Token": token}, params={"batchNo": BATCH, "size": 100})
    payload = response.json()
    assert response.ok and payload["code"] == 200, payload.get("message")
    return payload["data"]["rows"]


def stock(page):
    return next(r for r in read_rows(page, "list")
                if r["materialCode"] == "MAT-BDG-01" and r["locationCode"] == "A-01-01")


def run(browser):
    employee = login(browser, "prod_emp")
    keeper = login(browser, "wh_keeper")
    before = stock(employee)
    order = "E2E-" + uuid4().hex[:12]
    button(employee, "新建领料申请").click()
    form = employee.get_by_role("dialog")
    form.get_by_role("combobox").click()
    employee.get_by_role("option", name=re.compile("MAT-BDG-01")).click()
    form.get_by_role("spinbutton").fill("3")
    form.get_by_placeholder("选填，留空自动生成").fill(order)
    button(form, "提交申请").click()
    application = employee.get_by_role("row").filter(has_text=order)
    button(application, "提交").click()
    expect(button(application, "提交")).to_be_hidden()
    expect(button(application, "审批")).to_have_count(0)

    keeper.reload()
    approval = keeper.get_by_role("row").filter(has_text=order)
    button(approval, "审批").click()
    button(approval, "生成领料单").click()
    warehouse = keeper.get_by_role("dialog")
    warehouse.get_by_role("combobox").click()
    keeper.get_by_role("option", name="原材料仓", exact=True).click()
    with keeper.expect_response(lambda r: r.request.method == "POST"
                                and r.url.split("?")[0].endswith("/api/pick/document")) as result:
        button(warehouse, "生成领料单").click()
    payload = result.value.json()
    assert payload["code"] == 200, payload.get("message")
    document = payload["data"]
    row = keeper.get_by_role("row").filter(has_text=document["pickNo"])
    button(row, "配料锁库").click()
    work = keeper.get_by_role("dialog")
    line = work.get_by_role("row").filter(has_text=BATCH).filter(has_text="A-01-01")
    line.get_by_role("spinbutton").fill("3")
    submit_dialog(keeper)
    assert stock(employee)["lockedQuantity"] == before["lockedQuantity"] + 3
    button(row, "复核").click()
    work.get_by_role("spinbutton").fill("2")
    submit_dialog(keeper)
    button(row, "完成").click()
    prompt = keeper.get_by_role("dialog")
    prompt.get_by_role("textbox").fill("验收员")
    prompt.locator(".el-message-box__btns .el-button--primary").click()
    button(row, "退料").click()
    work.get_by_role("spinbutton").fill("1")
    work.get_by_placeholder("填写退料原因").fill(order)
    return_url = BASE + f"/api/pick/document/{document['pickId']}/return"
    with keeper.expect_request(lambda req: req.method == "POST" and req.url == return_url) as sent:
        submit_dialog(keeper)
    body = sent.value.post_data_json
    assert body.get("requestId")
    token = keeper.evaluate("localStorage.getItem('wms_v3_token')")
    replay = keeper.request.post(return_url, data=body, headers={"X-Token": token})
    assert replay.ok and replay.json()["code"] == 200


    button(row, "明细").click()
    work.locator(".el-table__expand-icon").click()
    history = work.locator(".el-table__expanded-cell").get_by_role("row").filter(has_text=order)
    expect(history.get_by_role("cell").nth(1)).to_have_text(re.compile(r"^1(?:\.0+)?$"))
    after = stock(employee)
    assert after["quantity"] == before["quantity"] - 1
    assert after["lockedQuantity"] == before["lockedQuantity"]
    ledger = [(r["referenceType"], r["transactionType"], r["quantity"])
              for r in read_rows(employee, "transactions")
              if r["referenceId"] == document["pickId"] and r["referenceType"] in ("PICK", "PICK_RETURN")]
    assert sorted(ledger) == sorted([("PICK", "LOCK", 3), ("PICK", "UNLOCK", -3),
                                     ("PICK", "OUT", -2), ("PICK_RETURN", "IN", 1)]), ledger


if __name__ == "__main__":
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch()
        try:
            run(browser)
        finally:
            browser.close()
