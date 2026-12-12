# Hosted browser demonstration

Run the initialization command in [README.md](README.md) before the audience
arrives. Open the deployed site's `/login` URL in current Chrome or Edge.
Sign in as **341-ppdK** with **341-ppdK** for a local demo, or use the password set by the server operator. Select existing
demo students by their full English names on **Students**. Use pagination or
change the page size if the list spans multiple pages. Enable **Include
archived** when looking for demo-15.

## Prepared students

| Student                            | Initial activities in order                            | What to show                                                                |
| ---------------------------------- | ------------------------------------------------------ | --------------------------------------------------------------------------- |
| demo-01-Empty plan and profile     | None                                                   | Profile validation, support defaults and choosing activities                |
| demo-02-Choice Help and Finish     | Everyday objects                                       | Guided choice activity, local save, finish and Star                         |
| demo-03-Order Demo and Sound       | Daily sequences                                        | Ordering, undo, examples and Leaf                                           |
| demo-04-Skip and neutral result    | Everyday objects                                       | Skip through an activity to a neutral result                                |
| demo-05-Stop and unfinished items  | Daily sequences                                        | Break, resume and the difference between unfinished and unstarted questions |
| demo-06-Parallel A choice          | Everyday objects → Daily sequences                     | First independent learner                                                   |
| demo-07-Parallel B order           | Daily sequences → Count one to five                    | Second independent learner                                                  |
| demo-08-Parallel C count           | Count one to five → Everyday objects                   | Third independent learner                                                   |
| demo-09-Batch A successful update  | Everyday objects                                       | Successful recipient of a bulk update                                       |
| demo-10-Batch B version conflict   | Daily sequences                                        | Real version conflict while changing a plan                                 |
| demo-11-Batch C failed-only retry  | Count one to five                                      | Compare recipient results and review the retry set                          |
| demo-12-Report three end states    | Everyday objects → Daily sequences → Count one to five | Three confirmed samples covering completed, skipped and stopped work        |
| demo-13-Report leaf and example    | Daily sequences                                        | One confirmed Leaf practice with ordering demonstration evidence            |
| demo-14-Empty report and filters   | Count one to five                                      | Empty report, missing rate denominators and date filters                    |
| demo-15-Archived read-only profile | Everyday objects                                       | Archived identity and unavailable preparation                               |
| demo-16-Frozen versus next plan    | Daily sequences                                        | Compare frozen current work with the next plan and support settings         |

## Walk through a teaching session

1. On **Students**, open demo-01 and choose **Edit profile**. Clear **Alias**
   and try **Save changes** to show validation. Cancel the edit. Open its
   **Activities** to show the initial empty plan. Choose a candidate activity
   and discard it to keep the baseline for the next presenter.
2. Open demo-02. Review **Activities** and confirm **Everyday objects** is
   already selected. Open **Prepare learning**, click **Prepare learning**
   on that page and wait for the ready checks. Click **Start learning** and
   then **Start activity** in the learner view.
3. Answer **Cup**, **Shoe**, **Book**, **Spoon** and **Bag**. Try a wrong
   choice before the correct one on one question. Choose **Help** before
   selecting the answer on another. After a saved step, refresh and click
   **Continue learning** if prompted to show that the same practice resumes.
   Select **Continue** between questions and **Finish activity** on the last.
4. At **Activity completed**, wait for **Star confirmed**. Choose **Ask teacher
   to finish**, enter **341-ppdK** and its password, and click **Verify teacher**.
   To demonstrate the teacher check, try **341-ppdK-b** with its own password
   first, then use the original teacher. Choose **Finish session…** and
   confirm **Finish session**. If closure is unconfirmed, choose
   **Check closure status** in the same browser and keep its saved records.
5. On **Progress**, choose **All dates** and **All activities**, then **Apply**.
   Choose **Quick view → Open full detail** for the new practice. Review
   the version, reward, time and item outcomes.
6. For demo-03, prepare **Daily sequences**. The first order is **Wet hands →
   Use soap → Rinse hands**. Try **Undo last card** and **Check**. Use
   **Help → Done with example** for a later question. On the last question the
   correct order is **Wash hands → Put fruit on plate → Eat the snack**.
   Finish the activity, wait for **Leaf confirmed**, then end the session
   with the original teacher.
7. For demo-04, use **Skip this question** through the pack to show
   **Finished with skips**. For demo-05, use **Break** and **Continue
   learning**, then **Break → Stop this activity → Stop activity** before
   answering. Wait for service confirmation on each practice before ending
   its session.

## Parallel teaching, frozen plans and reporting

1. Sign in separately in four browser profiles or devices. Use three for
   demo-06, demo-07 and demo-08. Keep the fourth on the teacher roster.
   Prepare each learner and begin its first activity. Make a choice in A,
   order cards in B and skip or pause in C. In the fourth browser open or
   manage another student while all three learners remain active.
2. Start demo-16 in an independent profile while the teacher browser is
   available. In the teacher browser change the next plan from
   **Daily sequences** to **Everyday objects** and save. In the learner
   browser confirm that the current ordering activity remains available.
   Finish or stop the learner's activity and end the session. Restore the
   original plan manually if you want to present this checkpoint again.
3. To show the batch editor, select demo-09, demo-10 and demo-11 from the
   roster and choose **Set activities**. Review each proposed change. For a
   real conflict, first save a different plan for demo-10 in the independent
   teacher profile. Return to the original batch editor and apply its stale
   selection. Review the failed row using **Load latest** and retry only the
   rejected recipient.
4. Open demo-12 **Progress**, select **All dates / All activities**, and
   click **Apply**. Inspect the three confirmed practices using **Quick view**
   and **Open full detail**. The samples cover correct on first try, retry,
   hint, demonstration, skipped, unstarted and unfinished outcomes. Try a
   date filter and restore **All dates** afterwards.
5. Open demo-13 to show the confirmed Leaf and ordering example. Open
   demo-14 for the empty report. Go back to **Students**, turn on **Include
   archived**, and open demo-15 to show the retained profile.
6. Finish each active lesson with its original teacher or cancel unused
   preparation. Preserving the normal closure flow leaves the next rehearsal
   ready to start.

The deployed site uses real HTTP endpoints and PostgreSQL. The sample answer
events represent fictional practices, so their timestamps and duration are
for demonstration. The local Demo Desk launcher and its controlled Mock fault
fixtures remain part of the developer environment. The hosted steps above
use the matching students and regular browser controls. After seven days,
choose **All dates** to find the original sample history.
