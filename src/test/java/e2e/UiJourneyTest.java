package e2e;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.StaleElementReferenceException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.time.Duration;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/** Clicks through the real page in Chrome. Add -Dheadless=false to watch it. */
@DisplayName("Journeys through the page")
class UiJourneyTest extends AppTestBase {
    private WebDriver browser;
    private WebDriverWait wait;

    @BeforeEach
    void openBrowser() {
        ChromeOptions options = new ChromeOptions();
        if (!"false".equals(System.getProperty("headless"))) options.addArguments("--headless=new");
        options.addArguments("--window-size=1400,1000");
        String binary = System.getProperty("chrome.binary");
        if (binary != null) options.setBinary(binary);
        if (Boolean.getBoolean("chrome.noSandbox")) options.addArguments("--no-sandbox"); // containers running as root
        browser = new ChromeDriver(options);
        wait = new WebDriverWait(browser, Duration.ofSeconds(10));
        wait.ignoring(StaleElementReferenceException.class); // tables are redrawn after each action
    }

    @AfterEach
    void closeBrowser() {
        if (browser != null) browser.quit();
    }

    @Test
    @DisplayName("Renew fills the form, and Enroll creates a new subscription")
    void renew() throws Exception {
        int plan = plan("Month", 100, 1);
        int member = member("Ui Member", "0790000021");
        ok(enroll(member, plan, LocalDate.now(), 5));
        JsonNode old = subscriptions(member).get(0);

        open("subscriptions");
        click(By.xpath("//table[@id='sTable']/tbody/tr[contains(.,'Ui Member')]//button[normalize-space()='Renew']"));
        LocalDate next = LocalDate.parse(old.get("endDate").asText()).plusDays(1);
        assertEquals(String.valueOf(member), value("eMember"));
        assertEquals(String.valueOf(plan), value("ePlan"));
        assertEquals(next.toString(), value("eStart"));

        browser.findElement(By.id("eInitial")).sendKeys("5");
        click(By.xpath("//button[normalize-space()='Enroll']"));
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.id("sMsg"), "Enrollment successful"));
        wait.until(ExpectedConditions.numberOfElementsToBe(
                By.xpath("//table[@id='sTable']/tbody/tr[contains(.,'Ui Member')]"), 2));

        assertEquals(next.toString(), subscriptions(member).get(1).get("startDate").asText());
        assertEquals(old.get("endDate"), subscriptions(member).get(0).get("endDate"));
    }

    @Test
    @DisplayName("Mark Paid pays the fee, and it stays paid after a reload")
    void markPaid() throws Exception {
        int plan = plan("Quarter", 100, 3);
        int member = member("Late Member", "0790000022");
        ok(enroll(member, plan, LocalDate.now().minusDays(70), 5));
        By buttons = By.xpath("//tr[contains(.,'Late Member')]//button[starts-with(normalize-space(),'Mark Paid')]");

        open("finance");
        wait.until(ExpectedConditions.elementToBeClickable(buttons));
        for (int left = browser.findElements(buttons).size() - 1; left >= 0; left--) {
            click(buttons);
            wait.until(ExpectedConditions.numberOfElementsToBe(buttons, left));
        }

        browser.navigate().refresh();
        wait.until(ExpectedConditions.presenceOfElementLocated(By.xpath("//tr[contains(.,'Late Member')]")));
        assertTrue(browser.findElements(buttons).isEmpty());
        JsonNode details = get("/api/members/" + member + "/details");
        assertFalse(details.get("lateFees").isEmpty(), "the member must have late fees");
        assertEquals(0, details.get("unpaidLateFees").asDouble());
    }

    private void open(String page) {
        browser.get("http://localhost:" + PORT + "/#" + page);
    }

    private void click(By target) {
        wait.until(d -> {
            d.findElement(target).click();
            return true;
        });
    }

    private String value(String id) {
        return browser.findElement(By.id(id)).getDomProperty("value");
    }
}
